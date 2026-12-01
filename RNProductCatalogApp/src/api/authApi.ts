import { ApiError, LoginRequest, LoginResponse } from '../types';
import { isFiniteNumber, isObject, isString, request } from './apiClient';

const isLoginResponse = (data: unknown): data is LoginResponse =>
  isObject(data) &&
  isFiniteNumber(data.id) &&
  isString(data.username) &&
  isString(data.accessToken) &&
  data.accessToken.length > 0 &&
  isString(data.refreshToken);

/** POST /auth/login */
export async function login(
  credentials: LoginRequest,
  signal?: AbortSignal,
): Promise<LoginResponse> {
  const username = credentials.username.trim();
  if (!username || !credentials.password) {
    throw new ApiError('validation', 'Username and password are required.');
  }

  return request<LoginResponse>('/auth/login', isLoginResponse, {
    method: 'POST',
    body: { ...credentials, username },
    signal,
  });
}
