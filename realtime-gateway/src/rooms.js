/**
 * Room names. Organization IDs always come from the VERIFIED token, never from client input,
 * so a socket can never join another tenant's rooms.
 *
 * org:<id>  everyone in the organization: presence, catalogue alerts, team-visible job progress
 * user:<id> one person: their own notifications and job progress
 */
export const rooms = {
  organization: (organizationId) => `org:${organizationId}`,
  user: (userId) => `user:${userId}`,
};
