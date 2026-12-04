# ADR-0002 — Estratégia de armazenamento de imagens em produção via `PhotoStorageService`

- **Status:** Aceito e implementado (Cloudflare R2 definido para produção na Issue #22 devido ao filesystem efêmero do Render Free)
- **Data:** 2026-12-02 (atualizado na Issue #22)
- **Issue relacionada:** #14 (base para #22 e #24; consome abstração entregue na #13)

---

## Contexto

Na **Issue #13**, o backend recebeu o fluxo completo de upload, validação, reprocessamento e entrega pública de fotos dos integrantes da equipe:
- A regra de negócio em `TeamService` e os controladores (`AdminTeamController` e `PublicMediaController`) dependem exclusivamente da interface `PhotoStorageService`.
- O processamento em `ImageProcessingService` valida assinatura binária real (`JPEG`, `PNG`, `WEBP`), verifica dimensões e total de pixels antes da decodificação completa, aplica orientação EXIF, descarta metadados e converte a imagem para JPEG canônico (até `512px`, com fundo branco quando há transparência) armazenado sob nome `UUID.jpg`.
- A implementação atual `LocalPhotoStorageService` grava os arquivos em diretório configurável via `NUPEE_STORAGE_TEAM_DIR` (padrão local `../uploads/team`) com proteção contra *path traversal* e links simbólicos.
- Os endpoints atuais preservam o contrato público e administrativo expondo `photoUrl` relativa (`/api/public/media/team/{filename}`) sem vazar `photoFilename`.

Até este momento, o provedor de hospedagem e a infraestrutura definitiva de produção ainda **não foram escolhidos**, decisão prevista para a **Issue #22**.

---

## Problema e motivação

O armazenamento local em desenvolvimento depende de um sistema de arquivos local (`uploads/team`). Em produção, a durabilidade das imagens após redeploys depende diretamente das garantias oferecidas pela hospedagem escolhida:
- Em servidores ou plataformas com disco persistente, o diretório local sobrevive a atualizações da aplicação.
- Em plataformas com sistema de arquivos efêmero, todo conteúdo salvo localmente no container é perdido a cada redeploy ou reinicialização.

É necessário definir a estratégia para produção de modo que:
1. Não haja acoplamento prematuro a um provedor específico nem bloqueio antes da definição de hospedagem.
2. O contrato atual da API (`POST /api/admin/team/{id}/photo`, `DELETE /api/admin/team/{id}/photo`, `GET /api/public/media/team/{filename}`) e o campo `photoUrl` permaneçam preservados.
3. A perda de fotos após redeploy seja evitada quando não houver disco persistente.

---

## Alternativas consideradas

### Alternativa A — Volume persistente no servidor/hospedagem
- **Descrição:** manter `LocalPhotoStorageService` em produção apontando `NUPEE_STORAGE_TEAM_DIR` para um volume ou diretório persistente montado fora da imagem do container.
- **Vantagens:** nenhuma dependência externa de nuvem, ausência de SDKs/credenciais adicionais no backend e aderência imediata ao código já testado na Issue #13.
- **Desvantagens:** inviável em plataformas com disco efêmero; exige incluir o diretório de imagens na rotina de backup/restauração fora do banco de dados; limitado a instância única com acesso ao volume.

### Alternativa B — Object Storage compatível com S3 (incluindo Cloudflare R2 como possibilidade)
- **Descrição:** criar uma implementação S3-compatível de `PhotoStorageService` (por exemplo utilizando Cloudflare R2 ou outro serviço compatível com a API S3), mantendo o restante do domínio inalterado.
- **Vantagens:** independência total do sistema de arquivos do container, durabilidade gerenciada pelo provedor e compatibilidade com deploys stateless em PaaS efêmeras.
- **Desvantagens:** exige adicionar cliente S3 no backend, gerenciar credenciais e configurações de bucket/endpoint e testar integração com armazenamento remoto ou emulador compatível.

---

## Decisão

Adotar uma **decisão condicional** guiada pela infraestrutura que vier a ser escolhida na **Issue #22**, mantendo `PhotoStorageService` como fronteira arquitetural única:

1. **Cenário 1 — Hospedagem com volume persistente disponível** (VPS, servidor institucional ou PaaS com disco persistente montado):
   - **Manter `LocalPhotoStorageService`** em produção, apontando `NUPEE_STORAGE_TEAM_DIR` para o caminho montado no volume persistente.
   - **Backup obrigatório:** incluir o diretório/volume persistente de fotos no planejamento operacional de backup e restauração da **Issue #24**, em conjunto com o backup do PostgreSQL.
2. **Cenário 2 — Hospedagem sem volume persistente** (PaaS com sistema de arquivos efêmero):
   - **Implementar um adaptador S3-compatível de `PhotoStorageService`** antes da entrada em produção (Issue #22), podendo utilizar **Cloudflare R2** ou outro serviço compatível com a API S3.
   - Não escolher neste momento um provedor definitivo enquanto a hospedagem não estiver fechada.
3. **Invariantes de contrato e arquitetura:**
   - **Preservar `PhotoStorageService`** como abstração entre serviços/controladores e o meio físico de armazenamento.
   - **Preservar o contrato atual da API e o formato de `photoUrl`** (`/api/public/media/team/{filename}`), de modo que frontend público, painel administrativo e regras de `TeamService` continuem funcionando sem alterações de contrato, independentemente da implementação ativa de `PhotoStorageService`.

---

## Justificativas

- A abstração `PhotoStorageService` já isola integralmente leitura, escrita e exclusão de fotos, tornando a troca entre armazenamento local e S3-compatível uma decisão de configuração/adaptador sem impacto no domínio.
- Como o NUPEE possui pequeno volume esperado de fotos padronizadas em JPEG de até `512px`, não há necessidade de introduzir SDKs remotos, credenciais cloud ou custos/dependências operacionais antecipadas se o ambiente final oferecer disco persistente.
- Caso a hospedagem escolhida na Issue #22 seja efêmera, a regra explícita impede o risco crítico de perda de imagens em produção ao exigir o adaptador S3-compatível antes da publicação.

---

## Consequências

### Positivas
- Evita engenharia prematura e escolha forçada de provedor antes da definição de hospedagem.
- Garante que `TeamService`, DTOs e contratos HTTP permaneçam estáveis em qualquer cenário de infraestrutura.
- Estabelece critério objetivo para a Issue #22 (volume persistente vs. implementação S3-compatível) e para a Issue #24 (backup de disco quando local).

### Negativas
- Se a hospedagem escolhida não possuir volume persistente, haverá esforço adicional na etapa de infraestrutura para implementar, configurar e testar o adaptador S3-compatível de `PhotoStorageService`.
- No cenário com volume persistente, a equipe operacional precisa manter backup explícito dos arquivos físicos além do dump do PostgreSQL, e a escrita fica restrita a uma única instância conectada ao volume.

---

## Premissas e pontos pendentes

### Já decidido (consolidado na Issue #22)
- `PhotoStorageService` permanece como interface única de armazenamento; o contrato da API e `photoUrl` (`/api/public/media/team/{filename}`) são preservados sem expor o bucket diretamente ao público.
- **Implementação de produção definida (Cenário 2 — filesystem efêmero no Render Free):** adotado o **Cloudflare R2** via **`R2PhotoStorageService`** (selecionado por `NUPEE_STORAGE_PROVIDER=r2`), utilizando AWS SDK for Java v2 (`s3` + `url-connection-client`), região `auto`, `pathStyleAccessEnabled=true`, `chunkedEncodingEnabled=false`, checksums `WHEN_REQUIRED`, prefixo `team/` e validação UUIDv4 `.jpg`.
- **Desenvolvimento e testes:** **`LocalPhotoStorageService`** permanece ativo por padrão (`NUPEE_STORAGE_PROVIDER=local`) sem exigir credenciais ou variáveis `R2_*`.
- **Consistência PostgreSQL ↔ R2:** mantida serialização por integrante via lock pessimista (`PESSIMISTIC_WRITE`) e callbacks transacionais explícitos (`STATUS_COMMITTED` remove a foto antiga, `STATUS_ROLLED_BACK` remove a foto nova e `STATUS_UNKNOWN` evita limpeza registrando `warn`).
- Nenhuma premissa comercial (como limites de *free tier* ou valores de cobrança de provedores) é assumida como garantia arquitetural permanente.

### Pendente (homologação e Issue #24)
- **Homologação com bucket real (pós-deploy):** validar upload, leitura e exclusão ponta a ponta contra credenciais reais do Cloudflare R2 no Render.
- **Reconciliação / backup operacional (Issue #24):** definir rotina eventual de limpeza de objetos órfãos no bucket caso ocorram falhas pós-commit ou `STATUS_UNKNOWN`, além do backup do PostgreSQL no Neon.
