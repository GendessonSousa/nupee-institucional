import { SiteLayout } from './components/layout/SiteLayout';
import { INSTITUTIONAL_PRELIMINARY_CONTENT } from './data/institutionalContent';
import { TEAM_GROUP_PHOTO, TEAM_PRELIMINARY_MEMBERS, TEAM_SECTION_CONTENT } from './data/teamContent';
import { AboutSection } from './sections/AboutSection';
import { HeroSection } from './sections/HeroSection';
import { PillarsSection } from './sections/PillarsSection';
import { PurposeSection } from './sections/PurposeSection';
import { TeamSection } from './sections/TeamSection';
import './App.css';

export function App() {
  const content = INSTITUTIONAL_PRELIMINARY_CONTENT;

  return (
    <SiteLayout footerSummary={content.footerSummary} contact={content.contact}>
      <HeroSection
        eyebrow={content.heroEyebrow}
        description={content.heroDescription}
        quoteText={content.quoteText}
        quoteAuthor={content.quoteAuthor}
      />

      <AboutSection aboutSummary={content.aboutSummary} partner={content.partner} />

      <PillarsSection pillars={content.pillars} />

      <PurposeSection info={content} />

      <TeamSection
        members={TEAM_PRELIMINARY_MEMBERS}
        groupPhoto={TEAM_GROUP_PHOTO}
        content={TEAM_SECTION_CONTENT}
      />
    </SiteLayout>
  );
}

export default App;
