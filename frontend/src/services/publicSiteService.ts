import type { InstitutionalInfo } from '../types/institutional';
import type { TeamMember } from '../types/team';
import { apiRequest, resolveApiUrl } from './apiClient';

export function resolvePublicMediaUrl(photoUrl?: string | null): string | null {
  if (!photoUrl) {
    return null;
  }
  const trimmed = photoUrl.trim();
  return trimmed.length > 0 ? resolveApiUrl(trimmed) : null;
}

export const publicSiteService = {
  async getPublicInstitutional(signal?: AbortSignal): Promise<InstitutionalInfo> {
    return apiRequest<InstitutionalInfo>('/api/public/institutional', {
      method: 'GET',
      skipUnauthorizedHandler: true,
      signal,
    });
  },

  async getPublicTeam(signal?: AbortSignal): Promise<TeamMember[]> {
    const members = await apiRequest<TeamMember[]>('/api/public/team', {
      method: 'GET',
      skipUnauthorizedHandler: true,
      signal,
    });
    return members.map((member) => ({
      ...member,
      photoUrl: resolvePublicMediaUrl(member.photoUrl),
    }));
  },
};
