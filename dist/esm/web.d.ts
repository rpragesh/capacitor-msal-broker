import { WebPlugin } from '@capacitor/core';
import type { MsalBrokerPlugin, MsalBrokerInitOptions, MsalBrokerLoginOptions, MsalBrokerSilentOptions, MsalBrokerAuthResult, MsalBrokerAccount, MsalBrokerMAMOptions } from './definitions';
export declare class MsalBrokerWeb extends WebPlugin implements MsalBrokerPlugin {
    initialize(_options: MsalBrokerInitOptions): Promise<{
        success: boolean;
    }>;
    login(_options?: MsalBrokerLoginOptions): Promise<MsalBrokerAuthResult>;
    acquireTokenSilently(_options: MsalBrokerSilentOptions): Promise<MsalBrokerAuthResult>;
    getAccounts(): Promise<{
        accounts: MsalBrokerAccount[];
    }>;
    logout(): Promise<{
        success: boolean;
    }>;
    registerForMAM(_options: MsalBrokerMAMOptions): Promise<{
        success: boolean;
    }>;
    unregisterFromMAM(_options: {
        upn: string;
    }): Promise<{
        success: boolean;
    }>;
}
