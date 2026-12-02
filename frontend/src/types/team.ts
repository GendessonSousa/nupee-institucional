export type TeamMemberCategory = 'FACULTY' | 'STUDENT';

export interface TeamMemberLinks {
  lattesUrl?: string;
}

export interface TeamMember {
  id: string;
  name: string;
  category: TeamMemberCategory;
  isCoordinator?: boolean;
  role?: string;
  bio?: string;
  photoUrl?: string;
  links?: TeamMemberLinks;
  active: boolean;
  displayOrder: number;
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
