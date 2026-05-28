'use strict';

var core = require('@capacitor/core');

const MsalBroker = core.registerPlugin('MsalBroker', {
    web: () => Promise.resolve().then(function () { return web; }).then((m) => new m.MsalBrokerWeb()),
});

class MsalBrokerWeb extends core.WebPlugin {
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

var web = /*#__PURE__*/Object.freeze({
    __proto__: null,
    MsalBrokerWeb: MsalBrokerWeb
});

exports.MsalBroker = MsalBroker;
//# sourceMappingURL=plugin.cjs.js.map
