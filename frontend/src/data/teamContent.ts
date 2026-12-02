import nupeeGroupImg from '../assets/institutional/Nupee grupo.jpeg';
import type { TeamGroupPhoto, TeamMember, TeamSectionContent } from '../types/team';

/**
 * Fotografia coletiva oficial da equipe do NUPEE.
 * Desacoplada do componente de seção para futura substituição via API/painel.
 */
export const TEAM_GROUP_PHOTO: TeamGroupPhoto = {
  src: nupeeGroupImg,
  alt: 'Fotografia coletiva da equipe do NUPEE reunida em ambiente clínico',
  caption: 'FIG. 03 — FOTOGRAFIA COLETIVA DA EQUIPE NUPEE',
  sourceLabel: 'Registro institucional',
};

/**
 * Textos e avisos editoriais da seção de equipe.
 * Centralizados fora do componente para permitir substituição futura por dados confirmados via API.
 */
export const TEAM_SECTION_CONTENT: TeamSectionContent = {
  kicker: '04 • Equipe de Pesquisa',
  subtitle: 'Registro coletivo da equipe do NUPEE acompanhado da relação preliminar de integrantes.',
  provisionalNote: 'Nomes e informações preliminares do site atual • Em validação (Issue #4)',
  coordinatorBadge: 'Dados preliminares • Em validação',
  faculty: {
    kicker: 'Docentes',
    title: 'Corpo docente participante',
  },
  students: {
    kicker: 'Discentes',
    title: 'Relação preliminar de integrantes',
    note: 'Lista extraída da página atual do NUPEE, sem associação individual às pessoas na fotografia coletiva até confirmação da coordenação.',
  },
};

/**
 * Referências preliminares de equipe extraídas do site atual do NUPEE (páginas Quem Somos? e Integrantes NUPEE).
 * Conteúdo provisório sujeito à confirmação formal com a coordenação (Issue #4).
 * Os nomes abaixo não são associados individualmente às pessoas retratadas na foto coletiva.
 */
export const TEAM_PRELIMINARY_MEMBERS: TeamMember[] = [
  {
    id: 'faculty-francisco-nathizael',
    name: 'Prof. Dr. Francisco Nathizael Ribeiro Gonçalves',
    category: 'FACULTY',
    isCoordinator: true,
    role: 'Coordenador e Docente Responsável',
    bio: 'Cirurgião-Dentista graduado em Odontologia pela Universidade Federal do Ceará (2009). Especialista em Endodontia pela Universidade Federal do Ceará (2011), Ortodontia pela Faculdade Paulo Picanço (2016) e Dentística pela Faculdade Paulo Picanço (2022). Possui Mini Residência em Ortodontia pela Tweed Foundation (2015). Mestre em Ciências Odontológicas pela Unichristus (2023). Concluiu cursos avançados em Ultrassom em Endodontia (2024) e Endodontia Avançada (2024). Atualmente, é doutorando em Ciências Farmacêuticas pela Universidade Federal do Ceará (início em 2025). Professor da graduação em Odontologia e da pós-graduação em Endodontia na Faculdade Paulo Picanço.',
    links: {
      lattesUrl: 'http://lattes.cnpq.br/7180781016075353',
    },
    active: true,
    displayOrder: 1,
  },
  { id: 'student-01', name: 'Ana Ester Teles Castro', category: 'STUDENT', active: true, displayOrder: 2 },
  { id: 'student-02', name: 'Ana Vitória Alves Lopes', category: 'STUDENT', active: true, displayOrder: 3 },
  { id: 'student-03', name: 'David Lucas Nascimento Medeiros', category: 'STUDENT', active: true, displayOrder: 4 },
  { id: 'student-04', name: 'Isabelly Maria de Oliveira Lima', category: 'STUDENT', active: true, displayOrder: 5 },
  { id: 'student-05', name: 'Lucas da Silva dos Santos', category: 'STUDENT', active: true, displayOrder: 6 },
  { id: 'student-06', name: 'Maria Clara Braga de Sousa', category: 'STUDENT', active: true, displayOrder: 7 },
  { id: 'student-07', name: 'Maria Eduarda Carvalho da Silva', category: 'STUDENT', active: true, displayOrder: 8 },
  { id: 'student-08', name: 'Maria Lucília Sousa Teixeira', category: 'STUDENT', active: true, displayOrder: 9 },
  { id: 'student-09', name: 'Mariana Gomes de Oliveira', category: 'STUDENT', active: true, displayOrder: 10 },
  { id: 'student-10', name: 'Nicolly Lima Guedes', category: 'STUDENT', active: true, displayOrder: 11 },
  { id: 'student-11', name: 'Pedro Gustavo Moreira', category: 'STUDENT', active: true, displayOrder: 12 },
  { id: 'student-12', name: 'Pedro Lucas Mendes Cavalcanti', category: 'STUDENT', active: true, displayOrder: 13 },
];
