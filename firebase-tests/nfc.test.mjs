import { before, after, beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import { createHash, randomBytes } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, collection, getDoc, getDocs, setDoc, updateDoc, runTransaction, serverTimestamp } from 'firebase/firestore';
import { claimTag, cancelClaim } from '../functions/pairing.js';

let env;
const tokens = [randomBytes(32).toString('base64url'), randomBytes(32).toString('base64url')];
const hash = token => createHash('sha256').update(token).digest('hex');
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-you2',
    firestore: { rules: await readFile(new URL('../firestore.rules', import.meta.url), 'utf8') } });
});
after(async () => { await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await admin(async db => {
    await setDoc(doc(db, 'nfcKits/kit'), { active: true, ownerA: null, ownerB: null, coupleId: null });
    for (const [i, slot] of ['A', 'B'].entries()) {
      await setDoc(doc(db, `nfcTags/${hash(tokens[i])}`), { kitId: 'kit', slot });
    }
    for (const uid of ['alice', 'bob', 'eve']) await setDoc(doc(db, `users/${uid}`), { name: uid, coupleId: null });
  });
});

async function admin(callback) {
  let result;
  await env.withSecurityRulesDisabled(async context => { result = await callback(context.firestore()); });
  return result;
}
const client = uid => env.authenticatedContext(uid).firestore();
function adapter(db) {
  return {
    doc: path => doc(db, path),
    collection: path => ({ doc: () => doc(collection(db, path)) }),
    runTransaction: callback => runTransaction(db, callback),
  };
}
const claim = (uid, token) => admin(db => claimTag(adapter(db), uid, token, serverTimestamp));
const cancel = uid => admin(db => cancelClaim(adapter(db), uid));
const read = path => admin(async db => (await getDoc(doc(db, path))).data());

test('A then B creates one pair, preserves names and retries are idempotent', async () => {
  assert.equal((await claim('alice', tokens[0])).status, 'waiting');
  assert.equal((await claim('alice', tokens[0])).status, 'waiting');
  const result = await claim('bob', tokens[1]);
  assert.equal(result.status, 'paired');
  assert.deepEqual(await claim('alice', tokens[0]), result);
  assert.deepEqual(await claim('bob', tokens[1]), result);
  assert.deepEqual((await read(`couples/${result.coupleId}`)).memberIds, ['alice', 'bob']);
  assert.deepEqual(await read('users/alice'), { name: 'alice', coupleId: result.coupleId });
  assert.equal((await read('users/bob')).coupleId, result.coupleId);
  assert.equal((await read('nfcClaims/alice')).status, 'paired');
  assert.equal(await admin(async db => (await getDocs(collection(db, 'couples'))).size), 1);
  await assertSucceeds(getDoc(doc(client('alice'), 'users/bob')));
  await assertFails(getDoc(doc(client('eve'), `couples/${result.coupleId}`)));
});

test('B can arrive first', async () => {
  await claim('bob', tokens[1]);
  const result = await claim('alice', tokens[0]);
  assert.deepEqual((await read(`couples/${result.coupleId}`)).memberIds, ['alice', 'bob']);
});

test('two simultaneous partners converge on one pair', async () => {
  await Promise.all([claim('alice', tokens[0]), claim('bob', tokens[1])]);
  const a = await claim('alice', tokens[0]);
  assert.equal(a.status, 'paired');
  assert.deepEqual(a, await claim('bob', tokens[1]));
  assert.equal(await admin(async db => (await getDocs(collection(db, 'couples'))).size), 1);
});

test('simultaneous attempts to take one tag have only one winner', async () => {
  const results = await Promise.allSettled([claim('alice', tokens[0]), claim('eve', tokens[0])]);
  assert.equal(results.filter(r => r.status === 'fulfilled').length, 1);
  assert.equal(results.find(r => r.status === 'rejected').reason.code, 'already-exists');
});

test('one user cannot claim both tags or a second kit', async () => {
  await claim('alice', tokens[0]);
  await assert.rejects(claim('alice', tokens[1]), { code: 'failed-precondition' });
  const extra = randomBytes(32).toString('base64url');
  await admin(async db => {
    await setDoc(doc(db, 'nfcKits/second'), { active: true, ownerA: null, ownerB: null, coupleId: null });
    await setDoc(doc(db, `nfcTags/${hash(extra)}`), { kitId: 'second', slot: 'A' });
  });
  await assert.rejects(claim('alice', extra), { code: 'failed-precondition' });
  assert.equal((await read('nfcKits/second')).ownerA, null);
});

test('invalid, unknown, inactive tags and missing profiles leave kit unchanged', async () => {
  await assert.rejects(claim('', tokens[0]), { code: 'unauthenticated' });
  await assert.rejects(claim('alice', '../bad'), { code: 'invalid-argument' });
  await assert.rejects(claim('alice', randomBytes(32).toString('base64url')), { code: 'not-found' });
  await assert.rejects(claim('missing', tokens[0]), { code: 'failed-precondition' });
  await admin(db => updateDoc(doc(db, 'nfcKits/kit'), { active: false }));
  await assert.rejects(claim('alice', tokens[0]), { code: 'failed-precondition' });
  assert.equal((await read('nfcKits/kit')).ownerA, null);
});

test('an existing shared space is never overwritten, including while waiting', async () => {
  await admin(db => updateDoc(doc(db, 'users/eve'), { coupleId: 'existing' }));
  await assert.rejects(claim('eve', tokens[0]), { code: 'failed-precondition' });
  await claim('alice', tokens[0]);
  await admin(db => updateDoc(doc(db, 'users/alice'), { coupleId: 'existing' }));
  await assert.rejects(claim('bob', tokens[1]), { code: 'failed-precondition' });
  assert.equal((await read('users/alice')).coupleId, 'existing');
  assert.equal((await read('users/bob')).coupleId, null);
  assert.equal((await read('nfcKits/kit')).ownerB, null);
});

test('cancellation frees only the caller waiting slot and is idempotent', async () => {
  await claim('alice', tokens[0]);
  await cancel('eve');
  assert.equal((await read('nfcKits/kit')).ownerA, 'alice');
  await admin(db => updateDoc(doc(db, 'nfcKits/kit'), { active: false }));
  await cancel('alice');
  await cancel('alice');
  assert.equal((await read('nfcKits/kit')).ownerA, null);
  assert.equal(await read('nfcClaims/alice'), undefined);
});

test('a completed pair cannot be cancelled or stolen', async () => {
  await claim('alice', tokens[0]);
  await claim('bob', tokens[1]);
  await assert.rejects(cancel('alice'), { code: 'failed-precondition' });
  await assert.rejects(claim('eve', tokens[0]), { code: 'already-exists' });
  assert.equal((await read('nfcClaims/alice')).status, 'paired');
});

test('clients cannot read kits/tokens or forge claims; own status is readable', async () => {
  await claim('alice', tokens[0]);
  const alice = client('alice');
  await assertSucceeds(getDoc(doc(alice, 'nfcClaims/alice')));
  for (const db of [alice, client('eve'), env.unauthenticatedContext().firestore()]) {
    await assertFails(getDoc(doc(db, 'nfcKits/kit')));
    await assertFails(getDoc(doc(db, `nfcTags/${hash(tokens[0])}`)));
    await assertFails(getDocs(collection(db, 'nfcClaims')));
    await assertFails(setDoc(doc(db, 'nfcClaims/eve'), { kitId: 'kit', slot: 'B' }));
    await assertFails(updateDoc(doc(db, 'nfcKits/kit'), { ownerB: 'eve' }));
  }
  await assertFails(getDoc(doc(client('eve'), 'nfcClaims/alice')));
  await assertFails(updateDoc(doc(alice, 'nfcClaims/alice'), { status: 'paired' }));
});
