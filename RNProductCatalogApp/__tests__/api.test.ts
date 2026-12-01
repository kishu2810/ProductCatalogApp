import { getProductById } from '../src/api/productApi';
import { login } from '../src/api/authApi';
import { ApiError } from '../src/types';

const mockFetch = (status: number, body: string) =>
  jest.fn().mockResolvedValue({
    ok: status >= 200 && status < 300,
    status,
    text: () => Promise.resolve(body),
  });

const product = {
  id: 1,
  title: 'Mascara',
  description: 'Lash',
  price: 9.99,
  thumbnail: 'https://cdn.dummyjson.com/x.webp',
};

afterEach(() => jest.restoreAllMocks());

describe('productApi.getProductById', () => {
  it('returns a validated product', async () => {
    globalThis.fetch = mockFetch(200, JSON.stringify(product)) as any;
    await expect(getProductById(1)).resolves.toEqual(product);
    expect(globalThis.fetch).toHaveBeenCalledWith(
      'https://dummyjson.com/products/1',
      expect.objectContaining({ method: 'GET' }),
    );
  });

  it('maps HTTP errors and surfaces the server message', async () => {
    globalThis.fetch = mockFetch(404, '{"message":"Product not found"}') as any;
    await expect(getProductById(5)).rejects.toMatchObject({
      kind: 'http',
      status: 404,
      message: 'Product not found',
    });
  });

  it('rejects a response with the wrong shape', async () => {
    globalThis.fetch = mockFetch(200, '{"id":1}') as any;
    await expect(getProductById(1)).rejects.toMatchObject({
      kind: 'invalid_response',
    });
  });

  it('rejects non-JSON bodies', async () => {
    globalThis.fetch = mockFetch(200, '<html>') as any;
    await expect(getProductById(1)).rejects.toMatchObject({
      kind: 'invalid_response',
    });
  });

  it('maps network failures', async () => {
    globalThis.fetch = jest
      .fn()
      .mockRejectedValue(new TypeError('Network request failed')) as any;
    await expect(getProductById(1)).rejects.toMatchObject({ kind: 'network' });
  });

  it('validates the id before calling the network', async () => {
    globalThis.fetch = jest.fn() as any;
    await expect(getProductById(0)).rejects.toBeInstanceOf(ApiError);
    expect(globalThis.fetch).not.toHaveBeenCalled();
  });
});

describe('authApi.login', () => {
  it('POSTs JSON credentials to /auth/login', async () => {
    const response = {
      id: 1,
      username: 'emilys',
      email: 'e@x.com',
      firstName: 'Emily',
      lastName: 'J',
      gender: 'female',
      image: '',
      accessToken: 'a',
      refreshToken: 'r',
    };
    globalThis.fetch = mockFetch(200, JSON.stringify(response)) as any;
    await expect(
      login({ username: ' emilys ', password: 'p' }),
    ).resolves.toEqual(response);
    const [url, init] = (globalThis.fetch as jest.Mock).mock.calls[0];
    expect(url).toBe('https://dummyjson.com/auth/login');
    expect(init.method).toBe('POST');
    expect(init.headers['Content-Type']).toBe('application/json');
    expect(JSON.parse(init.body)).toEqual({
      username: 'emilys',
      password: 'p',
    });
  });

  it('rejects a response without an access token', async () => {
    globalThis.fetch = mockFetch(200, '{"id":1,"username":"emilys"}') as any;
    await expect(
      login({ username: 'emilys', password: 'p' }),
    ).rejects.toMatchObject({
      kind: 'invalid_response',
    });
  });
});
