-- Carga inicial do registro singleton institutional_info (id = 1).
-- ATENÇÃO: Todos os textos abaixo são referências preliminares extraídas do site atual do NUPEE
-- (conforme frontend/src/data/institutionalContent.ts) e permanecem pendentes de validação formal
-- com a coordenação na Issue #4 (docs/VALIDACAO_CONTEUDO_INSTITUCIONAL.md).
-- O campo group_photo_filename inicia como NULL até a integração futura do storage/upload no painel.

INSERT INTO institutional_info (
    id,
    hero_eyebrow,
    hero_description,
    quote_text,
    quote_author,
    about_summary,
    partner_name,
    partner_description,
    partner_url,
    teaching_description,
    research_description,
    extension_description,
    mission,
    vision,
    institutional_values,
    objectives,
    footer_summary,
    contact_email,
    instagram_handle,
    instagram_url,
    group_photo_filename
)
VALUES (
    1,
    'NUPEE • Pesquisa em Endodontia',
    'Seja bem-vindo(a) à página do Núcleo de Pesquisa e Estudos em Endodontia (NUPEE). Um espaço dedicado à produção científica, à inovação e à formação de pesquisadores, promovendo o desenvolvimento do conhecimento e a excelência acadêmica na Endodontia. Aqui, ensino, pesquisa e extensão se conectam para transformar ideias em descobertas e contribuir para o avanço da ciência odontológica.',
    'Na pesquisa, um resultado negativo não é um fracasso; é a prova de que um caminho não deve ser seguido.',
    'Thomas Edison',
    'A Liga de Iniciação Científica em Endodontia é uma organização acadêmica voltada para estudantes de Odontologia interessados em aprofundar conhecimentos científicos e clínicos na área da Endodontia. Seu principal objetivo é integrar os três pilares da universidade: ensino, pesquisa e extensão, proporcionando uma formação complementar à graduação.',
    'Faculdade Paulo Picanço (FACPP)',
    'A Faculdade Paulo Picanço (FACPP) é parceira institucional do Núcleo de Pesquisa e Estudos em Endodontia (NUPEE), contribuindo para o desenvolvimento de atividades de ensino, pesquisa e extensão. Essa parceria fortalece a formação acadêmica, incentiva a produção científica e promove a integração entre docentes, pesquisadores e estudantes, favorecendo a inovação e a excelência na área da Endodontia.',
    'https://faculdadepaulopicanco.edu.br/',
    'A especialização em Endodontia desempenha um papel essencial na formação de profissionais capacitados para o diagnóstico e tratamento das doenças da polpa dentária e dos tecidos periapicais. O ensino alia fundamentos científicos, prática clínica e atualização tecnológica, promovendo uma formação baseada em evidências. Dessa forma, prepara especialistas para oferecer tratamentos seguros, precisos e de alta qualidade aos pacientes.',
    'A pesquisa na especialização em Endodontia impulsiona o desenvolvimento de novas técnicas, materiais e protocolos clínicos, contribuindo para a evolução da prática odontológica. Nas instituições de ensino, a produção científica fortalece o pensamento crítico e incentiva a atuação baseada em evidências, promovendo inovação e excelência no cuidado ao paciente.',
    'A extensão universitária em Endodontia aproxima a instituição da comunidade por meio de ações educativas, preventivas e assistenciais. Essa integração fortalece a formação acadêmica, amplia o acesso à saúde bucal e promove impacto social positivo.',
    'Promover excelência em pesquisa, ensino e extensão em Endodontia, estimulando a produção científica, inovação e formação profissional. Incentivar estudantes e profissionais comprometidos com a ciência, fortalecendo a integração entre conhecimento, tecnologia e prática clínica, com atuação baseada em evidências e responsabilidade social.',
    'Ser referência nacional em pesquisa e educação continuada em Endodontia, destacando-se pela excelência científica, acadêmica e profissional. Contribuir para o avanço científico e tecnológico da especialidade, fortalecendo a formação e atualização de estudantes e profissionais, por meio da inovação, pesquisa e integração institucional.',
    'Ética e integridade científica, excelência acadêmica e inovação, trabalho colaborativo e compromisso com a educação continuada. Responsabilidade social e valorização da formação profissional, respeito à ciência, à pesquisa e ao desenvolvimento tecnológico, com atuação fundamentada na prática baseada em evidências.',
    'Desenvolver pesquisas científicas e incentivar a iniciação científica, apoiando projetos de graduação, mestrado, doutorado e pós-graduação. Promover cursos, workshops, palestras, jornadas e eventos científicos, estimular publicações e fortalecer parcerias nacionais e internacionais, integrando ensino, pesquisa e extensão em benefício da comunidade.',
    'Núcleo de Pesquisa e Estudos em Endodontia — espaço dedicado à produção científica, inovação e formação acadêmica integrando ensino, pesquisa e extensão.',
    'nupeefacpp@gmail.com',
    '@nupee_facpp',
    'https://www.instagram.com/nupee_facpp',
    NULL
)
ON CONFLICT (id) DO NOTHING;
