import Foundation
import Capacitor
import MSAL

/// Capacitor plugin for MSAL authentication with broker support for Intune/Conditional Access
@objc(MsalBrokerPlugin)
public class MsalBrokerPlugin: CAPPlugin, CAPBridgedPlugin {
    
    public let identifier = "MsalBrokerPlugin"
    public let jsName = "MsalBroker"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "initialize", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "login", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "logout", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "getAccounts", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "acquireTokenSilently", returnType: CAPPluginReturnPromise)
    ]
    
    private var applicationContext: MSALPublicClientApplication?
    private var scopes: [String] = []
    private var redirectUri: String?
    private var brokerEnabled: Bool = true
    
    // MARK: - Initialize
    
    @objc func initialize(_ call: CAPPluginCall) {
        guard let clientId = call.getString("clientId") else {
            call.reject("Missing required parameter: clientId")
            return
        }
        
        let tenant = call.getString("tenant") ?? "organizations"
        let authorityUrlString = call.getString("authorityUrl") ?? "https://login.microsoftonline.com/\(tenant)"
        self.scopes = call.getArray("scopes", String.self) ?? ["openid", "profile", "email", "User.Read"]
        self.redirectUri = call.getString("redirectUri")
        self.brokerEnabled = call.getBool("brokerEnabled") ?? true
        let keychainGroup = call.getString("keychainGroup") ?? "com.microsoft.adalcache"
        
        guard let authorityUrl = URL(string: authorityUrlString) else {
            call.reject("Invalid authority URL: \(authorityUrlString)")
            return
        }
        
        print("[MsalBroker] Initializing with clientId: \(clientId)")
        print("[MsalBroker] Authority URL: \(authorityUrlString)")
        print("[MsalBroker] Redirect URI: \(self.redirectUri ?? "nil")")
        print("[MsalBroker] Broker enabled: \(self.brokerEnabled)")
        print("[MsalBroker] Keychain group: \(keychainGroup)")
        
        do {
            let authority = try MSALAADAuthority(url: authorityUrl)
            
            let config = MSALPublicClientApplicationConfig(
                clientId: clientId,
                redirectUri: self.redirectUri,
                authority: authority
            )
            
            // Configure keychain sharing for SSO
            // For MSAL 2.7.0+, the SDK resolves TeamId at runtime
            config.cacheConfig.keychainSharingGroup = keychainGroup
            
            // Configure known authorities
            let knownAuthorities = call.getArray("knownAuthorities", String.self) ?? ["login.microsoftonline.com"]
            var msalAuthorities: [MSALAuthority] = [authority]
            for knownAuth in knownAuthorities {
                if let url = URL(string: "https://\(knownAuth)") {
                    if let auth = try? MSALAADAuthority(url: url) {
                        msalAuthorities.append(auth)
                    }
                }
            }
            config.knownAuthorities = msalAuthorities
            
            // Enable broker if requested
            if self.brokerEnabled {
                MSALGlobalConfig.brokerAvailability = .auto
                print("[MsalBroker] Broker availability set to: auto")
            } else {
                MSALGlobalConfig.brokerAvailability = .none
                print("[MsalBroker] Broker availability set to: none")
            }
            
            self.applicationContext = try MSALPublicClientApplication(configuration: config)
            
            print("[MsalBroker] Initialized successfully")
            call.resolve(["success": true])
            
        } catch {
            print("[MsalBroker] Initialization failed: \(error)")
            call.reject("Failed to initialize MSAL: \(error.localizedDescription)", nil, error)
        }
    }
    
    // MARK: - Login (Interactive)
    
    @objc func login(_ call: CAPPluginCall) {
        guard let applicationContext = self.applicationContext else {
            call.reject("MSAL not initialized. Call initialize() first.")
            return
        }
        
        guard let viewController = self.bridge?.viewController else {
            call.reject("No view controller available for presenting login UI")
            return
        }
        
        let loginHint = call.getString("loginHint")
        let promptValue = call.getString("prompt") ?? "selectAccount"
        
        DispatchQueue.main.async {
            let webviewParameters = MSALWebviewParameters(authPresentationViewController: viewController)
            
            // Configure for broker authentication
            // .default allows the system to choose (broker if available, otherwise embedded webview)
            webviewParameters.webviewType = .default
            
            // Don't use ephemeral session to allow SSO with broker
            webviewParameters.prefersEphemeralWebBrowserSession = false
            
            print("[MsalBroker] Starting interactive login")
            print("[MsalBroker] Webview type: default (broker-compatible)")
            print("[MsalBroker] Scopes: \(self.scopes)")
            
            let parameters = MSALInteractiveTokenParameters(scopes: self.scopes, webviewParameters: webviewParameters)
            
            // Set prompt type
            switch promptValue {
            case "login":
                parameters.promptType = .login
            case "consent":
                parameters.promptType = .consent
            case "none":
                parameters.promptType = .default
            default:
                parameters.promptType = .selectAccount
            }
            
            if let loginHint = loginHint {
                parameters.loginHint = loginHint
                print("[MsalBroker] Login hint: \(loginHint)")
            }
            
            applicationContext.acquireToken(with: parameters) { [weak self] (result, error) in
                if let error = error {
                    let nsError = error as NSError
                    print("[MsalBroker] Login error: \(error)")
                    print("[MsalBroker] Error domain: \(nsError.domain)")
                    print("[MsalBroker] Error code: \(nsError.code)")
                    
                    // Check for user cancellation
                    if nsError.domain == MSALErrorDomain {
                        if nsError.code == MSALError.userCanceled.rawValue {
                            call.reject("User cancelled login", "USER_CANCELLED", error)
                            return
                        }
                        if nsError.code == MSALError.interactionRequired.rawValue {
                            call.reject("Interaction required", "INTERACTION_REQUIRED", error)
                            return
                        }
                    }
                    
                    call.reject("Login failed: \(error.localizedDescription)", "LOGIN_ERROR", error)
                    return
                }
                
                guard let result = result else {
                    call.reject("Login succeeded but no result returned")
                    return
                }
                
                print("[MsalBroker] Login successful for user: \(result.account.username ?? "unknown")")
                call.resolve(self?.authResultToJSObject(result) ?? [:])
            }
        }
    }
    
    // MARK: - Acquire Token Silently
    
    @objc func acquireTokenSilently(_ call: CAPPluginCall) {
        guard let applicationContext = self.applicationContext else {
            call.reject("MSAL not initialized. Call initialize() first.")
            return
        }
        
        guard let identifier = call.getString("identifier") else {
            call.reject("Missing required parameter: identifier")
            return
        }
        
        let forceRefresh = call.getBool("forceRefresh") ?? false
        
        // Use custom scopes if provided, otherwise use default scopes from initialization
        let requestScopes = call.getArray("scopes", String.self) ?? self.scopes
        
        print("[MsalBroker] Attempting silent token acquisition for: \(identifier)")
        print("[MsalBroker] Using scopes: \(requestScopes)")
        
        // Try to find account by identifier
        var account: MSALAccount?
        
        account = try? applicationContext.account(forIdentifier: identifier)
        
        if account == nil {
            account = try? applicationContext.account(forUsername: identifier)
        }
        
        guard let msalAccount = account else {
            call.reject("Account not found for identifier: \(identifier)", "ACCOUNT_NOT_FOUND")
            return
        }
        
        let parameters = MSALSilentTokenParameters(scopes: requestScopes, account: msalAccount)
        parameters.forceRefresh = forceRefresh
        
        applicationContext.acquireTokenSilent(with: parameters) { [weak self] (result, error) in
            if let error = error {
                let nsError = error as NSError
                print("[MsalBroker] Silent acquisition error: \(error)")
                
                if nsError.domain == MSALErrorDomain && nsError.code == MSALError.interactionRequired.rawValue {
                    call.reject("Interaction required - silent auth not possible", "INTERACTION_REQUIRED", error)
                    return
                }
                
                call.reject("Silent token acquisition failed: \(error.localizedDescription)", "SILENT_ERROR", error)
                return
            }
            
            guard let result = result else {
                call.reject("Silent acquisition succeeded but no result returned")
                return
            }
            
            print("[MsalBroker] Silent acquisition successful")
            call.resolve(self?.authResultToJSObject(result) ?? [:])
        }
    }
    
    // MARK: - Get Accounts
    
    @objc func getAccounts(_ call: CAPPluginCall) {
        guard let applicationContext = self.applicationContext else {
            call.reject("MSAL not initialized. Call initialize() first.")
            return
        }
        
        do {
            let accounts = try applicationContext.allAccounts()
            let accountsArray = accounts.map { accountToJSObject($0) }
            
            print("[MsalBroker] Found \(accounts.count) account(s)")
            call.resolve(["accounts": accountsArray])
            
        } catch {
            print("[MsalBroker] Get accounts error: \(error)")
            call.reject("Failed to get accounts: \(error.localizedDescription)", nil, error)
        }
    }
    
    // MARK: - Logout
    
    @objc func logout(_ call: CAPPluginCall) {
        guard let applicationContext = self.applicationContext else {
            call.reject("MSAL not initialized. Call initialize() first.")
            return
        }
        
        do {
            let accounts = try applicationContext.allAccounts()
            
            if accounts.isEmpty {
                print("[MsalBroker] No accounts to sign out")
                call.resolve(["success": true])
                return
            }
            
            // Remove all accounts
            for account in accounts {
                try applicationContext.remove(account)
                print("[MsalBroker] Removed account: \(account.username ?? "unknown")")
            }
            
            print("[MsalBroker] Logout successful")
            call.resolve(["success": true])
            
        } catch {
            print("[MsalBroker] Logout error: \(error)")
            call.reject("Logout failed: \(error.localizedDescription)", nil, error)
        }
    }
    
    // MARK: - Helper Methods
    
    private func authResultToJSObject(_ result: MSALResult) -> [String: Any] {
        var ret: [String: Any] = [:]
        
        ret["accessToken"] = result.accessToken
        ret["idToken"] = result.idToken ?? ""
        ret["expiresOn"] = result.expiresOn?.timeIntervalSince1970 ?? 0
        ret["scopes"] = result.scopes
        ret["authority"] = result.authority.url.absoluteString
        ret["uniqueId"] = result.tenantProfile.identifier ?? ""
        ret["account"] = accountToJSObject(result.account)
        
        return ret
    }
    
    private func accountToJSObject(_ account: MSALAccount) -> [String: Any] {
        var ret: [String: Any] = [:]
        
        ret["username"] = account.username ?? ""
        ret["identifier"] = account.identifier ?? ""
        ret["environment"] = account.environment ?? ""
        ret["homeAccountId"] = account.homeAccountId?.identifier ?? ""
        ret["isSSOAccount"] = account.isSSOAccount
        
        // Include claims if available
        if let claims = account.accountClaims {
            var claimsDict: [String: Any] = [:]
            for (key, value) in claims {
                if let stringValue = value as? String {
                    claimsDict[key] = stringValue
                } else if let numberValue = value as? NSNumber {
                    claimsDict[key] = numberValue
                } else if let arrayValue = value as? [Any] {
                    claimsDict[key] = arrayValue
                }
            }
            ret["idTokenClaims"] = claimsDict
        }
        
        return ret
    }
}
