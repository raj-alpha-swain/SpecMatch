/** `ng serve`: same relative URLs; proxy.conf.json forwards them to the local services. */
export const environment = {
  production: false,
  apiBaseUrl: '/api/v1',
  realtimeUrl: '',
  realtimePath: '/socket.io',
};
