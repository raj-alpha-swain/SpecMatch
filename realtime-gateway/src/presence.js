/**
 * Tracks which staff users are online, per organization. A user counts as online while at least
 * one of their sockets (tabs/devices) is connected.
 *
 * In-memory on purpose: correct for a single gateway instance. Running several instances needs the
 * Socket.IO Redis adapter plus presence stored in Redis (P2 in the plan).
 */
export class PresenceRegistry {
  /** @type {Map<string, Map<string, { name: string, sockets: Set<string> }>>} organizationId -> userId -> entry */
  #organizations = new Map();

  /** @returns {boolean} true if this socket brought the user online */
  connect(organizationId, user, socketId) {
    let users = this.#organizations.get(organizationId);
    if (!users) {
      users = new Map();
      this.#organizations.set(organizationId, users);
    }
    let entry = users.get(user.userId);
    const wasOffline = !entry;
    if (!entry) {
      entry = { name: user.name, sockets: new Set() };
      users.set(user.userId, entry);
    }
    entry.sockets.add(socketId);
    return wasOffline;
  }

  /** @returns {boolean} true if this was the user's last socket (user went offline) */
  disconnect(organizationId, userId, socketId) {
    const users = this.#organizations.get(organizationId);
    const entry = users?.get(userId);
    if (!entry || !entry.sockets.delete(socketId)) {
      return false;
    }
    if (entry.sockets.size > 0) {
      return false;
    }
    users.delete(userId);
    if (users.size === 0) {
      this.#organizations.delete(organizationId);
    }
    return true;
  }

  /** @returns {{ userId: string, name: string }[]} */
  onlineUsers(organizationId) {
    const users = this.#organizations.get(organizationId);
    if (!users) {
      return [];
    }
    const result = [];
    for (const [userId, entry] of users) {
      result.push({ userId, name: entry.name });
    }
    return result;
  }
}
