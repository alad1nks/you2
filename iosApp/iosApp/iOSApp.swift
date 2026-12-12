import SwiftUI
import FirebaseCore
import FirebaseAppCheck
import CoreNFC
import Shared
import GoogleSignIn

@main
struct iOSApp: App {
    private let authProvider: FirebaseAuthProvider
    private let cloudProvider: FirebaseCloudProvider
    @StateObject private var systemBars = SystemBarsState()
    private let photoProvider: FirebasePhotoProvider
    private let nfcPairing: NfcPairing

    init() {
        #if DEBUG
        AppCheck.setAppCheckProviderFactory(AppCheckDebugProviderFactory())
        #else
        AppCheck.setAppCheckProviderFactory(You2AppCheckFactory())
        #endif
        FirebaseApp.configure()
        authProvider = FirebaseAuthProvider()
        cloudProvider = FirebaseCloudProvider()
        photoProvider = FirebasePhotoProvider()
        nfcPairing = NfcPairing(client: FirebaseNfcClient())
    }

    var body: some Scene {
        WindowGroup {
            ContentView(nfcPairing: nfcPairing, authProvider: authProvider, cloudProvider: cloudProvider, photoProvider: photoProvider, systemBars: systemBars)
                .onOpenURL { url in
                    if !nfcPairing.receiveUrl(url: url.absoluteString) {
                        GIDSignIn.sharedInstance.handle(url)
                    }
                }
                .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { activity in
                    if let url = activity.webpageURL, nfcPairing.receiveUrl(url: url.absoluteString) { return }
                    // Background NFC delivery can carry the URL in the NDEF payload.
                    for record in activity.ndefMessagePayload.records {
                        if let url = record.wellKnownTypeURIPayload(), nfcPairing.receiveUrl(url: url.absoluteString) { return }
                    }
                }
        }
    }
}

private final class You2AppCheckFactory: NSObject, AppCheckProviderFactory {
    func createProvider(with app: FirebaseApp) -> AppCheckProvider? {
        AppAttestProvider(app: app)
    }
}
