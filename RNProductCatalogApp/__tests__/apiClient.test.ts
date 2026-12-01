// Regression tests for issues found in the final review (body handling in apiClient).
import { getProductById } from '../src/api/productApi';

it('reports HTTP status for a non-JSON error body (e.g. proxy 502 HTML)', async () => {
  globalThis.fetch = jest.fn().mockResolvedValue({
    ok: false,
    status: 502,
    text: () => Promise.resolve('<html>Bad Gateway</html>'),
  }) as any;
  await expect(getProductById(1)).rejects.toMatchObject({
    kind: 'http',
    status: 502,
  });
});

it('maps a failure while reading the body to an ApiError', async () => {
  globalThis.fetch = jest.fn().mockResolvedValue({
    ok: true,
    status: 200,
    text: () => Promise.reject(new TypeError('Network request failed')),
  }) as any;
  await expect(getProductById(1)).rejects.toMatchObject({ kind: 'network' });
});

it('times out when the body stalls after headers arrive', async () => {
  jest.useFakeTimers();
  globalThis.fetch = jest.fn((_url, init) =>
    Promise.resolve({
      ok: true,
      status: 200,
      text: () =>
        new Promise((_res, rej) =>
          init.signal.addEventListener('abort', () =>
            rej(new Error('aborted')),
          ),
        ),
    }),
  ) as any;
  const p = getProductById(1).catch(e => e);
  await jest.advanceTimersByTimeAsync(16_000);
  expect(await p).toMatchObject({ kind: 'timeout' });
  jest.useRealTimers();
}, 2000);
