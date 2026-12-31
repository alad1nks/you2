import { createHash } from 'node:crypto';

export class PairingError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

function requireState(condition, message) {
  if (!condition) throw new PairingError('failed-precondition', message);
}

function validId(id) {
  return typeof id === 'string' && /^[A-Za-z0-9_-]{1,128}$/.test(id);
}

function waiting(claim) {
  return claim?.status === 'waiting' && claim.coupleId === null;
}

function validateKit(kit) {
  requireState(kit && typeof kit.active === 'boolean' &&
    [kit.ownerA, kit.ownerB].every(id => id === null || (typeof id === 'string' && id.length > 0 && !id.includes('/'))) &&
    (kit.coupleId === null
      ? kit.ownerA === null || kit.ownerB === null
      : validId(kit.coupleId) && kit.ownerA !== null && kit.ownerB !== null && kit.ownerA !== kit.ownerB), 'Invalid kit configuration.');
}

// db uses the Admin Firestore transaction API. The emulator tests adapt the Web SDK
// to this interface so the transaction logic can be tested without installing SDKs.
export async function claimTag(db, uid, token, timestamp) {
  if (typeof uid !== 'string' || !uid || uid.includes('/')) {
    throw new PairingError('unauthenticated', 'Sign in first.');
  }
  if (typeof token !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(token)) {
    throw new PairingError('invalid-argument', 'Invalid NFC token.');
  }
  const hash = createHash('sha256').update(token, 'utf8').digest('hex');
  const tagRef = db.doc(`nfcTags/${hash}`);
  const userRef = db.doc(`users/${uid}`);
  const claimRef = db.doc(`nfcClaims/${uid}`);
  const newPairRef = db.collection('couples').doc();

  return db.runTransaction(async tx => {
    const tag = (await tx.get(tagRef)).data();
    if (!tag) throw new PairingError('not-found', 'NFC tag is not registered.');
    requireState(validId(tag.kitId) && ['A', 'B'].includes(tag.slot), 'Invalid tag configuration.');
    const kitRef = db.doc(`nfcKits/${tag.kitId}`);
    const kit = (await tx.get(kitRef)).data();
    validateKit(kit);
    requireState(kit.active, 'This kit is not active.');
    const ownerKey = `owner${tag.slot}`;
    const otherKey = tag.slot === 'A' ? 'ownerB' : 'ownerA';
    if (kit[ownerKey] !== null && kit[ownerKey] !== uid) {
      throw new PairingError('already-exists', 'This tag is already claimed.');
    }
    requireState(kit[otherKey] !== uid, 'Use one tag per account.');
    const user = (await tx.get(userRef)).data();
    requireState(user && typeof user.name === 'string' && Object.hasOwn(user, 'coupleId'), 'Initialize your profile first.');
    const previous = (await tx.get(claimRef)).data();
    requireState(!previous || (previous.kitId === tag.kitId && previous.slot === tag.slot),
      'Cancel your previous NFC claim first.');

    if (kit.coupleId !== null) {
      requireState(kit[ownerKey] === uid && user.coupleId === kit.coupleId, 'Pair membership has changed.');
      const pair = (await tx.get(db.doc(`couples/${kit.coupleId}`))).data();
      requireState(pair && Array.isArray(pair.memberIds) && pair.memberIds.length === 2 &&
        pair.memberIds.includes(uid) && pair.memberIds.includes(kit[otherKey]), 'Pair membership has changed.');
      return { status: 'paired', coupleId: kit.coupleId };
    }

    // A reservation and its owner must agree before either can be rewritten.
    requireState(kit[ownerKey] === null ? !previous : waiting(previous), 'Claim ownership has changed.');
    // Ordinary invites remain available while waiting. Rechecking both profiles in
    // this transaction prevents an NFC claim from replacing a concurrently formed pair.
    requireState(user.coupleId === null, 'You already have a shared space.');
    if (kit[otherKey] === null) {
      tx.update(kitRef, { [ownerKey]: uid });
      tx.set(claimRef, { kitId: tag.kitId, slot: tag.slot, status: 'waiting', coupleId: null });
      return { status: 'waiting', coupleId: null };
    }

    const partnerRef = db.doc(`users/${kit[otherKey]}`);
    const partnerClaimRef = db.doc(`nfcClaims/${kit[otherKey]}`);
    const partner = (await tx.get(partnerRef)).data();
    const partnerClaim = (await tx.get(partnerClaimRef)).data();
    requireState(partner && typeof partner.name === 'string' && partner.coupleId === null,
      'Your partner needs an available profile.');
    requireState(partnerClaim?.kitId === tag.kitId && partnerClaim.slot === (tag.slot === 'A' ? 'B' : 'A') &&
      waiting(partnerClaim), 'Partner claim has changed.');
    // Admin writes bypass rules. Never replace an existing couple even on an ID collision.
    requireState(!(await tx.get(newPairRef)).data(), 'Shared space already exists.');
    const coupleId = newPairRef.id;
    const members = tag.slot === 'A' ? [uid, kit.ownerB] : [kit.ownerA, uid];
    tx.set(newPairRef, { memberIds: members, inviteId: null, createdAt: timestamp() });
    // New profiles can still have an empty name. All clients require nonblank
    // names when loading a completed space. Never derive one from private email.
    // Match Kotlin isBlank and the Unicode whitespace policy in firestore.rules.
    const membership = profile => /^[\p{Z}\x09-\x0D\x1C-\x1F]*$/u.test(profile.name)
      ? { coupleId, name: 'you2' } : { coupleId };
    tx.update(userRef, membership(user));
    tx.update(partnerRef, membership(partner));
    tx.update(kitRef, { [ownerKey]: uid, coupleId });
    tx.set(claimRef, { kitId: tag.kitId, slot: tag.slot, status: 'paired', coupleId });
    tx.update(partnerClaimRef, { status: 'paired', coupleId });
    return { status: 'paired', coupleId };
  });
}

export async function cancelClaim(db, uid) {
  if (typeof uid !== 'string' || !uid || uid.includes('/')) {
    throw new PairingError('unauthenticated', 'Sign in first.');
  }
  const claimRef = db.doc(`nfcClaims/${uid}`);
  return db.runTransaction(async tx => {
    const claim = (await tx.get(claimRef)).data();
    if (!claim) return { status: 'cancelled' };
    requireState(validId(claim.kitId) && ['A', 'B'].includes(claim.slot), 'Invalid claim configuration.');
    const kitRef = db.doc(`nfcKits/${claim.kitId}`);
    const kit = (await tx.get(kitRef)).data();
    validateKit(kit);
    requireState(kit.coupleId === null && waiting(claim), 'A completed pair cannot be cancelled here.');
    requireState(kit[`owner${claim.slot}`] === uid, 'Claim ownership has changed.');
    tx.update(kitRef, { [`owner${claim.slot}`]: null });
    tx.delete(claimRef);
    return { status: 'cancelled' };
  });
}
