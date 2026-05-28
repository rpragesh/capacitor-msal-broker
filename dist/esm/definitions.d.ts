export interface MsalBrokerAccount {
    username: string;
    identifier: string;
    environment: string;
    homeAccountId: string;
    isSSOAccount: boolean;
    idTokenClaims?: Record<string, unknown>;
}
export interface MsalBrokerAuthResult {
    accessToken: string;
    idToken: string;
    expiresOn: number;
    scopes: string[];
    authority: string;
    uniqueId: string;
    account: MsalBrokerAccount;
}
export interface MsalBrokerInitOptions {
    clientId: string;
    tenant?: string;
    authorityUrl?: string;
    scopes?: string[];
    redirectUri?: string;
    knownAuthorities?: string[];
    /** iOS only. Keychain sharing group for SSO across apps. Ignored on Android. */
    keychainGroup?: string;
    brokerEnabled?: boolean;
}
export interface MsalBrokerLoginOptions {
    loginHint?: string;
    prompt?: 'selectAccount' | 'login' | 'consent' | 'none';
}
export interface MsalBrokerSilentOptions {
    identifier: string;
    forceRefresh?: boolean;
    scopes?: string[];
}
export interface MsalBrokerMAMOptions {
    upn: string;
    aadId: string;
    tenantId: string;
    authority?: string;
}
export interface MsalBrokerPlugin {
    initialize(options: MsalBrokerInitOptions): Promise<{
        success: boolean;
    }>;
    login(options?: MsalBrokerLoginOptions): Promise<MsalBrokerAuthResult>;
    acquireTokenSilently(options: MsalBrokerSilentOptions): Promise<MsalBrokerAuthResult>;
    getAccounts(): Promise<{
        accounts: MsalBrokerAccount[];
    }>;
    logout(): Promise<{
        success: boolean;
    }>;
    registerForMAM(options: MsalBrokerMAMOptions): Promise<{
        success: boolean;
    }>;
    unregisterFromMAM(options: {
        upn: string;
    }): Promise<{
        success: boolean;
    }>;
}
