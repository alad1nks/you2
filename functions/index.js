import { initializeApp } from 'firebase-admin/app';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';
import { onCall, HttpsError } from 'firebase-functions/v2/https';
import { claimTag, cancelClaim, PairingError } from './pairing.js';

initializeApp();
const options = { region: 'us-central1', maxInstances: 2, enforceAppCheck: true };

function callable(operation) {
  return onCall(options, async request => {
    if (!request.auth) throw new HttpsError('unauthenticated', 'Sign in first.');
    // The SDK may finish obtaining credentials after the app switches accounts.
    // This is a consistency check; authorization still comes only from request.auth.
    if (request.data?.expectedUserId !== request.auth.uid) {
      throw new HttpsError('unauthenticated', 'The signed-in account has changed.');
    }
    try {
      return await operation(getFirestore(), request.auth.uid, request.data, FieldValue.serverTimestamp);
    } catch (error) {
      if (error instanceof PairingError) throw new HttpsError(error.code, error.message);
      // Do not expose tokens or Firestore document paths in client errors/logs.
      throw new HttpsError('internal', 'Could not complete NFC pairing. Please retry.');
    }
  });
}

export const claimNfcTag = callable((db, uid, data, timestamp) => claimTag(db, uid, data?.token, timestamp));
export const cancelNfcClaim = callable((db, uid) => cancelClaim(db, uid));
