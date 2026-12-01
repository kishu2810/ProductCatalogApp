import { ApiError, Product } from '../types';
import { isFiniteNumber, isObject, isString, request } from './apiClient';

const isProduct = (data: unknown): data is Product =>
  isObject(data) &&
  isFiniteNumber(data.id) &&
  isString(data.title) &&
  isString(data.description) &&
  isFiniteNumber(data.price) &&
  isString(data.thumbnail);

/** GET /products/{id} */
export async function getProductById(
  id: number,
  options: { token?: string; signal?: AbortSignal } = {},
): Promise<Product> {
  if (!Number.isInteger(id) || id <= 0) {
    throw new ApiError('validation', `Invalid product id: ${id}`);
  }

  return request<Product>(`/products/${id}`, isProduct, options);
}
