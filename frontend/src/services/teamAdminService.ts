import type {
  CreateTeamMemberPayload,
  TeamMember,
  TeamMemberOrderItem,
  UpdateTeamMemberPayload,
} from '../types/team';
import { apiRequest } from './apiClient';
import { resolvePublicMediaUrl } from './publicSiteService';

function normalizeMemberPhoto(member: TeamMember): TeamMember {
  return {
    ...member,
    photoUrl: resolvePublicMediaUrl(member.photoUrl),
  };
}

function normalizeMembersPhoto(members: TeamMember[]): TeamMember[] {
  return members.map(normalizeMemberPhoto);
}

export const teamAdminService = {
  async listMembers(signal?: AbortSignal): Promise<TeamMember[]> {
    const members = await apiRequest<TeamMember[]>('/api/admin/team', {
      method: 'GET',
      signal,
    });
    return normalizeMembersPhoto(members);
  },

  async getMember(id: string, signal?: AbortSignal): Promise<TeamMember> {
    const member = await apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}`, {
      method: 'GET',
      signal,
    });
    return normalizeMemberPhoto(member);
  },

  async createMember(payload: CreateTeamMemberPayload): Promise<TeamMember> {
    const member = await apiRequest<TeamMember>('/api/admin/team', {
      method: 'POST',
      body: payload,
    });
    return normalizeMemberPhoto(member);
  },

  async updateMember(id: string, payload: UpdateTeamMemberPayload): Promise<TeamMember> {
    const member = await apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    });
    return normalizeMemberPhoto(member);
  },

  async updateMemberStatus(id: string, active: boolean): Promise<TeamMember> {
    const member = await apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: { active },
    });
    return normalizeMemberPhoto(member);
  },

  async reorderMembers(items: TeamMemberOrderItem[]): Promise<TeamMember[]> {
    const members = await apiRequest<TeamMember[]>('/api/admin/team/reorder', {
      method: 'PATCH',
      body: { items },
    });
    return normalizeMembersPhoto(members);
  },

  async uploadMemberPhoto(id: string, file: File): Promise<TeamMember> {
    const formData = new FormData();
    formData.append('file', file);
    const member = await apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}/photo`, {
      method: 'POST',
      body: formData,
    });
    return normalizeMemberPhoto(member);
  },

  async deleteMemberPhoto(id: string): Promise<TeamMember> {
    const member = await apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}/photo`, {
      method: 'DELETE',
    });
    return normalizeMemberPhoto(member);
  },
};
