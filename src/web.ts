import { WebPlugin } from '@capacitor/core';

import type {
  MsalBrokerPlugin,
  MsalBrokerInitOptions,
  MsalBrokerLoginOptions,
  MsalBrokerSilentOptions,
  MsalBrokerAuthResult,
  MsalBrokerAccount,
  MsalBrokerMAMOptions,
} from './definitions';

export class MsalBrokerWeb extends WebPlugin implements MsalBrokerPlugin {
  async initialize(_options: MsalBrokerInitOptions): Promise<{ success: boolean }> {
    throw this.unimplemented('MSAL Broker is not available on web. Use @azure/msal-browser instead.');
  }

  async login(_options?: MsalBrokerLoginOptions): Promise<MsalBrokerAuthResult> {
    throw this.unimplemented('MSAL Broker is not available on web.');
  }

  async acquireTokenSilently(_options: MsalBrokerSilentOptions): Promise<MsalBrokerAuthResult> {
    throw this.unimplemented('MSAL Broker is not available on web.');
  }

  async getAccounts(): Promise<{ accounts: MsalBrokerAccount[] }> {
    throw this.unimplemented('MSAL Broker is not available on web.');
  }

  async logout(): Promise<{ success: boolean }> {
    throw this.unimplemented('MSAL Broker is not available on web.');
  }

  async registerForMAM(_options: MsalBrokerMAMOptions): Promise<{ success: boolean }> {
    throw this.unimplemented('MSAL Broker is not available on web.');
  }

  async unregisterFromMAM(_options: { upn: string }): Promise<{ success: boolean }> {
    throw this.unimplemented('MSAL Broker is not available on web.');
  }
}
