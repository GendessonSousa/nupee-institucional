import nupeeGroupImg from '../assets/institutional/Nupee grupo.jpeg';
import type { TeamGroupPhoto, TeamSectionContent } from '../types/team';

/**
 * Fotografia coletiva oficial da equipe do NUPEE.
 * Mantida estática até futura integração específica no contrato institucional.
 */
export const TEAM_GROUP_PHOTO: TeamGroupPhoto = {
  src: nupeeGroupImg,
  alt: 'Fotografia coletiva da equipe do NUPEE reunida em ambiente clínico',
  caption: 'FIG. 03 — FOTOGRAFIA COLETIVA DA EQUIPE NUPEE',
  sourceLabel: 'Registro institucional',
};

/**
 * Textos e avisos editoriais da seção de equipe.
 */
export const TEAM_SECTION_CONTENT: TeamSectionContent = {
  kicker: '04 • Equipe de Pesquisa',
  subtitle: 'Registro coletivo da equipe do NUPEE acompanhado da relação de integrantes ativos.',
  provisionalNote: 'Informações institucionais em validação (Issue #4)',
  coordinatorBadge: 'Dados preliminares • Em validação',
  faculty: {
    kicker: 'Docentes',
    title: 'Corpo docente participante',
  },
  students: {
    kicker: 'Discentes',
    title: 'Relação de integrantes',
    note: 'Sem associação individual às pessoas retratadas na fotografia coletiva.',
  },
};
