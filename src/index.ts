import { registerPlugin } from '@capacitor/core';

import type { MsalBrokerPlugin } from './definitions';

const MsalBroker = registerPlugin<MsalBrokerPlugin>('MsalBroker', {
  web: () => import('./web').then((m) => new m.MsalBrokerWeb()),
});

export * from './definitions';
export { MsalBroker };
