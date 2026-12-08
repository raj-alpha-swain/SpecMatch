import { User } from './user.model';

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  organizationName: string;
  fullName: string;
  email: string;
  password: string;
}

/** The refresh token is not here: core-service sets it as an HttpOnly cookie the app never sees. */
export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  user: User;
}
