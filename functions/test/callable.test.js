import { beforeEach, after, test } from 'node:test';
import assert from 'node:assert/strict';
import { createHash, randomBytes } from 'node:crypto';

if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error('Tests require the Firestore emulator.');
process.env.GCLOUD_PROJECT = 'demo-you2';
const { claimNfcTag, cancelNfcClaim } = await import('../index.js');
const { getFirestore } = await import('firebase-admin/firestore');
const { getApp, deleteApp } = await import('firebase-admin/app');
const db = getFirestore();
const tokens = [randomBytes(32).toString('base64url'), randomBytes(32).toString('base64url')];
const hash = value => createHash('sha256').update(value).digest('hex');
const invoke = (uid, token) => claimNfcTag.run({ auth: uid ? { uid } : undefined, data: { token, expectedUserId: uid } });

beforeEach(async () => {
  for (const name of ['users', 'couples', 'nfcClaims', 'nfcTags', 'nfcKits']) await db.recursiveDelete(db.collection(name));
  await db.doc('nfcKits/kit').set({ active: true, ownerA: null, ownerB: null, coupleId: null });
  for (const [i, slot] of ['A', 'B'].entries()) await db.doc(`nfcTags/${hash(tokens[i])}`).set({ kitId: 'kit', slot });
  for (const uid of ['alice', 'bob', 'eve']) await db.doc(`users/${uid}`).set({ name: uid, coupleId: null });
});
after(async () => { await deleteApp(getApp()); });

test('callable rejects missing auth and maps domain errors to HttpsError', async () => {
  await assert.rejects(invoke(null, tokens[0]), { code: 'unauthenticated' });
  await assert.rejects(claimNfcTag.run({ auth: { uid: 'bob' }, data: { token: tokens[0], expectedUserId: 'alice' } }),
    { code: 'unauthenticated' });
  await assert.rejects(invoke('alice', 'invalid'), { code: 'invalid-argument' });
  await assert.rejects(invoke('alice', randomBytes(32).toString('base64url')), { code: 'not-found' });
});

test('Admin SDK transactions complete a pair and retry without duplicating it', async () => {
  assert.equal((await invoke('alice', tokens[0])).status, 'waiting');
  const result = await invoke('bob', tokens[1]);
  assert.equal(result.status, 'paired');
  assert.deepEqual(await invoke('alice', tokens[0]), result);
  assert.equal((await db.doc('users/alice').get()).data().coupleId, result.coupleId);
  assert.equal((await db.collection('couples').get()).size, 1);
  await assert.rejects(invoke('eve', tokens[1]), { code: 'already-exists' });
  await assert.rejects(cancelNfcClaim.run({ auth: { uid: 'alice' }, data: { expectedUserId: 'alice' } }), { code: 'failed-precondition' });
});

test('pairing initializes unnamed profiles only on completion and preserves chosen names', async () => {
  await db.doc('users/alice').update({ name: '' });
  await invoke('alice', tokens[0]);
  assert.equal((await db.doc('users/alice').get()).data().name, '');
  await invoke('bob', tokens[1]);
  assert.equal((await db.doc('users/alice').get()).data().name, 'you2');
  assert.equal((await db.doc('users/bob').get()).data().name, 'bob');
});

test('both profiles get loadable names for Kotlin and Firestore whitespace', async () => {
  await db.doc('users/alice').update({ name: '\u001c\u00a0' });
  await db.doc('users/bob').update({ name: '\u3000\t' });
  await invoke('bob', tokens[1]);
  const result = await invoke('alice', tokens[0]);
  assert.equal(result.status, 'paired');
  for (const uid of ['alice', 'bob']) {
    assert.deepEqual((await db.doc('users/' + uid).get()).data(), { name: 'you2', coupleId: result.coupleId });
  }
});

test('cancel cannot release a reservation after switching accounts', async () => {
  await invoke('alice', tokens[0]);
  await assert.rejects(cancelNfcClaim.run({ auth: { uid: 'alice' }, data: { expectedUserId: 'bob' } }),
    { code: 'unauthenticated' });
  assert.equal((await db.doc('nfcKits/kit').get()).data().ownerA, 'alice');
  assert.equal((await db.doc('nfcClaims/alice').get()).data().status, 'waiting');
});

test('Admin SDK serializes competing claims and cancellation frees the slot', async () => {
  const results = await Promise.allSettled([invoke('alice', tokens[0]), invoke('eve', tokens[0])]);
  assert.equal(results.filter(result => result.status === 'fulfilled').length, 1);
  const owner = (await db.doc('nfcKits/kit').get()).data().ownerA;
  await cancelNfcClaim.run({ auth: { uid: owner }, data: { expectedUserId: owner } });
  assert.equal((await db.doc('nfcKits/kit').get()).data().ownerA, null);
  assert.equal((await invoke('bob', tokens[0])).status, 'waiting');
});

test('cancel racing completion either frees A or preserves the complete kit', async () => {
  await invoke('alice', tokens[0]);
  const read = async path => (await db.doc(path).get()).data();
  const [cancelled, result] = await Promise.allSettled([
    cancelNfcClaim.run({ auth: { uid: 'alice' }, data: { expectedUserId: 'alice' } }),
    invoke('bob', tokens[1]),
  ]);
  assert.equal(result.status, 'fulfilled');
  const kit = await read('nfcKits/kit');
  assert.equal(kit.ownerB, 'bob');
  if (cancelled.status === 'fulfilled') {
    assert.equal(result.value.status, 'waiting');
    assert.equal(kit.ownerA, null);
    assert.equal(kit.coupleId, null);
    assert.equal(await read('nfcClaims/alice'), undefined);
  } else {
    assert.equal(cancelled.reason.code, 'failed-precondition');
    assert.equal(result.value.status, 'paired');
    assert.equal(kit.ownerA, 'alice');
    assert.equal(kit.coupleId, result.value.coupleId);
    assert.deepEqual((await read('couples/' + kit.coupleId)).memberIds, ['alice', 'bob']);
  }
});
