export type UserRole = 'ADMIN' | 'ANALYST' | 'VIEWER';
export type UserStatus = 'ACTIVE' | 'DISABLED';

/** Mirrors core-service UserResponse. */
export interface User {
  id: number;
  email: string;
  fullName: string;
  role: UserRole;
  status: UserStatus;
  phone: string | null;
  organizationId: number;
  organizationName: string;
  lastLoginAt: string | null;
  createdAt: string;
}

export const ROLE_LABELS: Record<UserRole, string> = {
  ADMIN: 'Admin',
  ANALYST: 'Analyst',
  VIEWER: 'Viewer',
};
