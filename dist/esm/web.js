import { WebPlugin } from '@capacitor/core';
export class MsalBrokerWeb extends WebPlugin {
    async initialize(_options) {
        throw this.unimplemented('MSAL Broker is not available on web. Use @azure/msal-browser instead.');
    }
    async login(_options) {
        throw this.unimplemented('MSAL Broker is not available on web.');
    }
    async acquireTokenSilently(_options) {
        throw this.unimplemented('MSAL Broker is not available on web.');
    }
    async getAccounts() {
        throw this.unimplemented('MSAL Broker is not available on web.');
    }
    async logout() {
        throw this.unimplemented('MSAL Broker is not available on web.');
    }
    async registerForMAM(_options) {
        throw this.unimplemented('MSAL Broker is not available on web.');
    }
    async unregisterFromMAM(_options) {
        throw this.unimplemented('MSAL Broker is not available on web.');
    }
}
//# sourceMappingURL=web.js.map