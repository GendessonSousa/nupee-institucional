export type TeamMemberCategory = 'FACULTY' | 'STUDENT';

export interface TeamMemberLinks {
  lattesUrl?: string | null;
}

export interface TeamMember {
  id: string;
  name: string;
  category: TeamMemberCategory;
  isCoordinator?: boolean;
  role?: string | null;
  bio?: string | null;
  photoUrl?: string | null;
  links?: TeamMemberLinks | null;
  active: boolean;
  displayOrder: number;
}

export interface CreateTeamMemberPayload {
  name: string;
  category: TeamMemberCategory;
  isCoordinator: boolean;
  role: string | null;
  bio: string | null;
  lattesUrl: string | null;
  active: boolean;
  displayOrder: number;
}

export interface UpdateTeamMemberPayload {
  name: string;
  category: TeamMemberCategory;
  isCoordinator: boolean;
  role: string | null;
  bio: string | null;
  lattesUrl: string | null;
  active: boolean;
  displayOrder: number;
}

export interface TeamMemberOrderItem {
  id: number;
  displayOrder: number;
}

export interface ReorderTeamMembersPayload {
  items: TeamMemberOrderItem[];
}

export interface TeamGroupPhoto {
  src: string;
  alt: string;
  caption?: string;
  sourceLabel?: string;
}

export interface TeamGroupCopy {
  kicker: string;
  title: string;
  note?: string;
}

export interface TeamSectionContent {
  kicker: string;
  subtitle?: string;
  provisionalNote?: string;
  coordinatorBadge?: string;
  faculty: TeamGroupCopy;
  students: TeamGroupCopy;
}
