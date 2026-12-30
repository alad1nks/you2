import FirebaseAuth
import FirebaseFirestore
import FirebaseFunctions
import Foundation
import Shared

final class FirebaseNfcClient: NfcClient {
    private let functions = Functions.functions(region: "us-central1")
    private let pendingKey = "you2.nfc.pending"

    func loadPending() -> NfcPending? {
        guard let value = UserDefaults.standard.dictionary(forKey: pendingKey),
              let token = value["token"] as? String,
              NfcLinks.shared.token(url: "https://you2-ae09a.web.app/nfc/" + token) != nil else { return nil }
        return NfcPending(token: token, userId: value["userId"] as? String)
    }

    func savePending(pending: NfcPending?) {
        guard let pending else {
            UserDefaults.standard.removeObject(forKey: pendingKey)
            return
        }
        var value = ["token": pending.token]
        if let uid = pending.userId { value["userId"] = uid }
        UserDefaults.standard.set(value, forKey: pendingKey)
    }

    func claim(userId: String, token: String, complete: @escaping (NfcClaimStatus?, NfcFailure?) -> Void) {
        guard Auth.auth().currentUser?.uid == userId else { complete(nil, .access); return }
        functions.httpsCallable("claimNfcTag").call(["token": token, "expectedUserId": userId]) { result, error in
            guard Auth.auth().currentUser?.uid == userId else { return }
            if let error { complete(nil, Self.failure(error)); return }
            let value = (result?.data as? [String: Any])?["status"] as? String
            switch value {
            case "waiting": complete(.waiting, nil)
            case "paired": complete(.paired, nil)
            default: complete(nil, .unknown)
            }
        }
    }

    func cancel(userId: String, complete: @escaping (NfcFailure?) -> Void) {
        guard Auth.auth().currentUser?.uid == userId else { complete(.access); return }
        functions.httpsCallable("cancelNfcClaim").call(["expectedUserId": userId]) { result, error in
            guard Auth.auth().currentUser?.uid == userId else { return }
            if let error { complete(Self.failure(error)); return }
            let status = (result?.data as? [String: Any])?["status"] as? String
            complete(status == "cancelled" ? nil : .unknown)
        }
    }

    func observe(userId: String, onChange_ onChange: @escaping (NfcClaimStatus?, NfcFailure?) -> Void) -> () -> Void {
        var active = true
        let listener = Firestore.firestore().document("nfcClaims/" + userId)
            .addSnapshotListener(includeMetadataChanges: true) { snapshot, error in
                guard active, Auth.auth().currentUser?.uid == userId else { return }
                if error != nil { onChange(nil, .network); return }
                guard let snapshot, !snapshot.metadata.isFromCache else { return }
                switch snapshot.get("status") as? String {
                case "waiting": onChange(.waiting, nil)
                case "paired": onChange(.paired, nil)
                default: onChange(NfcClaimStatus.none, nil)
                }
            }
        return { active = false; listener.remove() }
    }

    private static func failure(_ error: Error) -> NfcFailure {
        let error = error as NSError
        guard error.domain == FunctionsErrorDomain else { return .unknown }
        switch FunctionsErrorCode(rawValue: error.code) {
        case .invalidArgument, .notFound: return .invalidTag
        case .alreadyExists: return .claimed
        case .failedPrecondition: return .conflict
        case .unauthenticated, .permissionDenied: return .access
        case .unavailable, .deadlineExceeded, .resourceExhausted: return .network
        default: return .unknown
        }
    }
}
