// ---------- Auth ----------

export interface LoginRequest {
  username: string;
  password: string;
  /** Token lifetime in minutes (DummyJSON default: 60). */
  expiresInMins?: number;
}

export interface LoginResponse {
  id: number;
  username: string;
  email: string;
  firstName: string;
  lastName: string;
  gender: string;
  image: string;
  accessToken: string;
  refreshToken: string;
}

// ---------- Products ----------

export interface ProductDimensions {
  width: number;
  height: number;
  depth: number;
}

export interface ProductReview {
  rating: number;
  comment: string;
  date: string;
  reviewerName: string;
  reviewerEmail: string;
}

export interface Product {
  id: number;
  title: string;
  description: string;
  price: number;
  thumbnail: string;
  category?: string;
  discountPercentage?: number;
  rating?: number;
  stock?: number;
  brand?: string;
  images?: string[];
  tags?: string[];
  dimensions?: ProductDimensions;
  reviews?: ProductReview[];
}

// ---------- API errors ----------

export type ApiErrorKind =
  | 'network' // no connectivity / DNS / TLS failure
  | 'timeout' // request exceeded the configured timeout
  | 'http' // non-2xx status from the server
  | 'invalid_response' // body was not JSON or did not match the expected shape
  | 'validation' // invalid input rejected before sending the request
  | 'cancelled'; // aborted by the caller (e.g. component unmounted)

export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly status?: number;

  constructor(kind: ApiErrorKind, message: string, status?: number) {
    super(message);
    this.name = 'ApiError';
    this.kind = kind;
    this.status = status;
  }
}
