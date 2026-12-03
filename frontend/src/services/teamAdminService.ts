import type {
  CreateTeamMemberPayload,
  TeamMember,
  TeamMemberOrderItem,
  UpdateTeamMemberPayload,
} from '../types/team';
import { apiRequest } from './apiClient';

export const teamAdminService = {
  async listMembers(signal?: AbortSignal): Promise<TeamMember[]> {
    return apiRequest<TeamMember[]>('/api/admin/team', {
      method: 'GET',
      signal,
    });
  },

  async getMember(id: string, signal?: AbortSignal): Promise<TeamMember> {
    return apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}`, {
      method: 'GET',
      signal,
    });
  },

  async createMember(payload: CreateTeamMemberPayload): Promise<TeamMember> {
    return apiRequest<TeamMember>('/api/admin/team', {
      method: 'POST',
      body: payload,
    });
  },

  async updateMember(id: string, payload: UpdateTeamMemberPayload): Promise<TeamMember> {
    return apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    });
  },

  async updateMemberStatus(id: string, active: boolean): Promise<TeamMember> {
    return apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: { active },
    });
  },

  async reorderMembers(items: TeamMemberOrderItem[]): Promise<TeamMember[]> {
    return apiRequest<TeamMember[]>('/api/admin/team/reorder', {
      method: 'PATCH',
      body: { items },
    });
  },

  async uploadMemberPhoto(id: string, file: File): Promise<TeamMember> {
    const formData = new FormData();
    formData.append('file', file);
    return apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}/photo`, {
      method: 'POST',
      body: formData,
    });
  },

  async deleteMemberPhoto(id: string): Promise<TeamMember> {
    return apiRequest<TeamMember>(`/api/admin/team/${encodeURIComponent(id)}/photo`, {
      method: 'DELETE',
    });
  },
};
