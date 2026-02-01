import { registerPlugin } from '@capacitor/core';
const MsalBroker = registerPlugin('MsalBroker', {
    web: () => import('./web').then((m) => new m.MsalBrokerWeb()),
});
export * from './definitions';
export { MsalBroker };
//# sourceMappingURL=index.js.map