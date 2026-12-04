# NUPEE Institucional

Repositório oficial do site institucional público e painel administrativo do **Núcleo de Pesquisa e Estudos em Endodontia (NUPEE)**.

---

## Stack Atual

- **Backend:** Java 21 (LTS), Spring Boot 4.2.0, Spring Security (sessão HTTP + proteção CSRF), Spring Data JPA, Flyway, PostgreSQL 16, AWS SDK for Java v2 (`2.59.16`, S3 compatível com Cloudflare R2), TwelveMonkeys WebP & Metadata Extractor.
- **Frontend:** Node.js 24, React 19, TypeScript, Vite 8, React Router 7, Vitest.
- **Infraestrutura / Deploy:** Docker multi-stage, Docker Compose (desenvolvimento), Cloudflare Pages + Cloudflare Pages Functions (`/api/*`), Render Free, Neon PostgreSQL e Cloudflare R2.

---

## Arquitetura de Produção

Em produção, o sistema opera sem domínio próprio mantendo frontend e API sob a **mesma origem** para o navegador:

```text
Navegador
  │
  ├── /* (páginas SPA e estáticos) ──▶ Cloudflare Pages (frontend/dist)
  │
  └── /api e /api/* (API e fotos)  ──▶ Cloudflare Pages Functions (functions/api/[[path]].ts)
                                              │  proxy HTTPS (BACKEND_ORIGIN)
                                              ▼
                                       Render Free (Docker: backend/Dockerfile)
                                         ├── PostgreSQL ──▶ Neon Free (Flyway + JPA)
                                         └── Fotos JPEG ──▶ Cloudflare R2 (bucket privado via S3 API)
```

- O navegador sempre consome caminhos relativos (`/api/...`), inclusive para fotos da equipe (`/api/public/media/team/{uuid}.jpg`).
- Como `/api` e o frontend compartilham a mesma origem no domínio do Cloudflare Pages, os cookies `JSESSIONID` (`HttpOnly`, `Secure`, `SameSite=Lax`) e `XSRF-TOKEN` (`Secure`, `SameSite=Lax`) funcionam como cookies *first-party*.

---

## Estrutura do Repositório

```text
nupee-institucional/
├── .github/workflows/ci.yml                 # CI backend (Maven/Testcontainers) e frontend (Vitest/tsc/Vite)
├── backend/
│   ├── Dockerfile                           # Build multi-stage JDK 21 -> JRE 21 Alpine (usuário não-root)
│   ├── .dockerignore
│   ├── pom.xml
│   └── src/
│       ├── main/java/br/edu/nupee/          # auth, common, institutional, media (local + R2), team
│       └── main/resources/
│           ├── application.yml              # Configuração segura padrão de produção
│           ├── application-local.yml        # Perfil explícito para dev local HTTP
│           └── db/migration/                # Migrations Flyway (V1, V2)
├── frontend/
│   ├── Dockerfile                           # Alternativa containerizada (Node 24 -> Nginx Alpine não-root :8080)
│   ├── .dockerignore
│   ├── nginx.conf                           # Fallback SPA para /login e /admin/* no container Nginx
│   ├── functions/api/[[path]].ts            # Cloudflare Pages Function proxy para /api e /api/*
│   ├── public/_routes.json                  # Restringe execução de Functions apenas a /api e /api/*
│   ├── tests/functions/apiProxy.test.ts     # Testes automatizados do proxy
│   └── src/                                 # Aplicação React + TypeScript + Vite
├── docs/
│   ├── VALIDACAO_CONTEUDO_INSTITUCIONAL.md
│   └── adr/
│       ├── 0001-autenticacao-sessao-spring-security-csrf.md
│       └── 0002-armazenamento-imagens-producao.md
├── uploads/team/                            # Diretório local de fotos apenas para desenvolvimento
├── .env.example                             # Modelo de variáveis locais
└── compose.yaml                             # PostgreSQL 16 local com volume persistente
```

---

## Pré-requisitos Locais

- **Java 21 (LTS)** (`java -version`)
- **Node.js 24+** e **npm** (`node -v`, `npm -v`)
- **Docker** e **Docker Compose** (`docker --version`, `docker compose version`)
- *Observação:* o backend usa o Maven Wrapper (`backend/mvnw` / `backend/mvnw.cmd`) e não exige Maven global.

---

## Execução Local com Docker Compose

### 1. Configurar variáveis de ambiente locais

Copie [.env.example](.env.example) para `.env` na raiz do projeto (não versione `.env` nem segredos reais):

- **Windows (PowerShell):**
  ```powershell
  Copy-Item .env.example .env
  ```
- **Linux / macOS:**
  ```bash
  cp .env.example .env
  ```

### 2. Iniciar e verificar o PostgreSQL local

```bash
docker compose up -d
docker compose ps
```

O serviço `postgres` deve exibir `(healthy)`. Para parar preservando os dados no volume `nupee_postgres_data`:

```bash
docker compose down
```

*(Evite `docker compose down -v`, pois apaga o volume local do banco.)*

---

## Executando o Backend Localmente

Entre em `backend/`:

```bash
cd backend
```

### Rodar os testes (JUnit 5 + Testcontainers)

- **Windows (PowerShell):**
  ```powershell
  .\mvnw.cmd clean test
  ```
- **Linux / macOS:**
  ```bash
  ./mvnw clean test
  ```

### Subir a API em desenvolvimento (HTTP local)

`application.yml` assume padrões de produção (`SESSION_COOKIE_SECURE=true`, `CORS_ALLOWED_ORIGINS` vazio e `NUPEE_STORAGE_PROVIDER=local`). Para rodar localmente com o Vite (`http://localhost:5173`), ative explicitamente o perfil `local`:

- **Windows (PowerShell):**
  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
  ```
- **Linux / macOS:**
  ```bash
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
  ```

A API sobe por padrão em `http://localhost:8080` com verificação em `GET /api/health`.

---

## Executando o Frontend Localmente

Entre em `frontend/`:

```bash
cd frontend
npm ci
npm run dev
```

Em desenvolvimento, [frontend/vite.config.ts](frontend/vite.config.ts) faz proxy de `/api` para `http://localhost:8080` mantendo o mesmo `Host` para cookies e CSRF.

### Testes, typecheck e build de produção

```bash
npm test
npm run typecheck
npm run build
```

*(No Windows PowerShell, utilize `npm.cmd` caso a política de execução bloqueie `npm`.)*

O build gera `frontend/dist/` já contendo `dist/index.html`, `dist/assets/*` e `dist/_routes.json`.

---

## Containers Docker

### Backend (`backend/Dockerfile`)

- Build multi-stage com `eclipse-temurin:21-jdk-alpine` (compila com `-DskipTests`) e runtime `eclipse-temurin:21-jre-alpine` rodando com usuário não-root `nupee`.
- Copia apenas o fat JAR executável (`/app/app.jar`), aplica memória conservadora para o Render Free (`JAVA_OPTS` com `-XX:MaxRAMPercentage=70.0 -XX:InitialRAMPercentage=35.0`) e respeita a variável `PORT` (`${PORT:${SERVER_PORT:8080}}`).

```bash
docker build -t nupee-backend:local ./backend
```

Exemplo de execução local conectando a um PostgreSQL existente na rede Docker (utilizando apenas placeholders):

```bash
docker run --rm -p 8080:8080 \
  -e PORT=8080 \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://<host>:<porta>/<banco>" \
  -e SPRING_DATASOURCE_USERNAME="<usuario>" \
  -e SPRING_DATASOURCE_PASSWORD="<senha>" \
  nupee-backend:local
```

### Frontend alternativo (`frontend/Dockerfile`)

> Alternativa containerizada apenas para homologação ou hospedagem alternativa; **não** é usada no Cloudflare Pages (que publica diretamente `frontend/dist`).

- Build multi-stage com Node 24 (`npm ci` + `npm run build`) e runtime `nginx:1.27-alpine` como usuário não-root `nginx` na porta `8080`, com fallback SPA para `/login` e `/admin/*` configurado em [frontend/nginx.conf](frontend/nginx.conf).

```bash
docker build -t nupee-frontend:local ./frontend
docker run --rm -p 8080:8080 nupee-frontend:local
```

---

## Proxy `/api` no Cloudflare Pages Functions

- [frontend/functions/api/[[path]].ts](frontend/functions/api/%5B%5Bpath%5D%5D.ts) intercepta `/api` e `/api/*` e encaminha as requisições via `fetch(..., { redirect: 'manual' })` para `BACKEND_ORIGIN` (exigindo URL `https://` válida sem caminho, query ou credenciais embutidas).
- Preserva método, pathname, query string, stream do body (incluindo `multipart/form-data` com `boundary`), `Cookie`, `X-XSRF-TOKEN`, `Authorization` e `Origin`.
- Remove cabeçalhos *hop-by-hop* e `Host` do cliente, sobrescreve `X-Forwarded-Host` e `X-Forwarded-Proto` com base na requisição recebida e retorna todos os `Set-Cookie` individualmente com `Headers.getSetCookie()` + `append()` sem concatená-los nem inserir `Domain`.
- [frontend/public/_routes.json](frontend/public/_routes.json) → `frontend/dist/_routes.json` restringe a execução de Functions exclusivamente a `"/api"` e `"/api/*"`, mantendo `/`, `/login`, `/admin/institucional`, `/admin/equipe` e arquivos estáticos fora da execução de Functions.

---

## Guia de Configuração para Deploy

### 1. Neon PostgreSQL (Free)
1. Crie um projeto PostgreSQL no Neon e copie a string de conexão TLS (`?sslmode=require`).
2. Converta para formato JDBC em `SPRING_DATASOURCE_URL`: `jdbc:postgresql://<neon-host>/<database>?sslmode=require`.
3. O schema (`V1`) e os dados institucionais iniciais (`V2`) são aplicados automaticamente pelo Flyway na inicialização do backend.
4. O pool HikariCP já vem ajustado em [application.yml](backend/src/main/resources/application.yml) para o *scale-to-zero* do Neon (`minimum-idle: 0`, `maximum-pool-size: 5`, `idle-timeout: 120000`, `max-lifetime: 240000`, `connection-timeout: 15000`, `keepalive-time: 0`).

### 2. Cloudflare R2
1. Crie um bucket privado no Cloudflare R2 (não habilite acesso público direto ao bucket).
2. Gere um API Token S3 com permissão de leitura e gravação restrita ao bucket criado e anote `R2_ENDPOINT` (`https://<account-id>.r2.cloudflarestorage.com`), `R2_ACCESS_KEY_ID` e `R2_SECRET_ACCESS_KEY`.
3. O backend processa e valida imagens no upload (`ImageProcessingService`), grava objetos `<uuid>.jpg` sob `team/` e os serve exclusivamente via `GET /api/public/media/team/{filename}`.

### 3. Render Free (Backend Docker)
1. Crie um Web Service conectado ao repositório com **Runtime = Docker**, **Root Directory = `.`** e **Dockerfile Path = `backend/Dockerfile`** (ou Root `backend` com `Dockerfile` em `Dockerfile` e contexto compatível — recomenda-se Root `backend` com Dockerfile `./Dockerfile`, alinhado ao `.dockerignore` em `backend/`).
2. Configure o Health Check Path para `/api/health`.
3. Cadastre todas as variáveis de ambiente e segredos no painel do Render (ver tabela abaixo), sem ativar o perfil `local`.

### 4. Cloudflare Pages (Frontend + Proxy Functions)
1. Crie um projeto Pages conectado ao repositório com:
   - **Root directory:** `frontend`
   - **Build command:** `npm run build`
   - **Build output directory:** `dist`
2. Em **Settings → Environment variables**, defina `BACKEND_ORIGIN` apontando para a URL HTTPS base do serviço no Render (somente origem, sem `/` final). **Não** defina `VITE_API_BASE_URL` no build.
3. Após obter a URL final `https://<projeto>.pages.dev`, atualize `CORS_ALLOWED_ORIGINS` no painel do Render com essa origem exata.

---

## Variáveis de Ambiente

### Desenvolvimento Local (`.env` baseado em `.env.example`)

| Variável | Obrigatória | Padrão | Finalidade |
| :--- | :---: | :---: | :--- |
| `POSTGRES_DB` | Sim (Compose) | `nupee_dev` | Nome do banco PostgreSQL local |
| `POSTGRES_USER` | Sim (Compose) | `nupee_dev` | Usuário do banco local |
| `POSTGRES_PASSWORD` | Sim (Segredo local) | — | Senha do PostgreSQL local |
| `POSTGRES_PORT` | Não | `5432` | Porta exposta do PostgreSQL |
| `SPRING_PROFILES_ACTIVE` | Local: `local` | — | Ativa defaults HTTP em `application-local.yml` (nunca usar em produção) |
| `CORS_ALLOWED_ORIGINS` | Não (perfil `local`) | `http://localhost:5173` | Origem do Vite dev |
| `SESSION_COOKIE_SECURE` | Não (perfil `local`) | `false` no perfil `local` | Permite cookie em HTTP local |
| `NUPEE_STORAGE_TEAM_DIR` | Não | `../uploads/team` | Diretório local de fotos quando `provider=local` |

### Produção — Render Free (Backend)

| Variável | Classificação | Padrão no código | Descrição |
| :--- | :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | Obrigatória | Localhost dev | URL JDBC do Neon com `?sslmode=require` |
| `SPRING_DATASOURCE_USERNAME` | Obrigatória | `nupee_dev` | Usuário do banco Neon |
| `SPRING_DATASOURCE_PASSWORD` | **Segredo (Obrigatória)** | Vazio | Cadastrar somente no painel do Render |
| `CORS_ALLOWED_ORIGINS` | Obrigatória | Vazio | Origem HTTPS exata do Pages (sem `*` ou `/` final) |
| `NUPEE_STORAGE_PROVIDER` | Obrigatória p/ R2 | `local` | Definir `r2` em produção |
| `R2_ENDPOINT` | Obrigatória p/ `r2` | Vazio | Endpoint S3 do R2 (`https://<account-id>.r2.cloudflarestorage.com`) |
| `R2_BUCKET` | Obrigatória p/ `r2` | Vazio | Nome em minúsculas do bucket privado no R2 |
| `R2_ACCESS_KEY_ID` | **Segredo (Obrigatória p/ `r2`)** | Vazio | Cadastrar somente no painel do Render |
| `R2_SECRET_ACCESS_KEY` | **Segredo (Obrigatória p/ `r2`)** | Vazio | Cadastrar somente no painel do Render |
| `R2_REGION` | Opcional / Padrão | `auto` | Região S3 exigida pelo R2 |
| `R2_KEY_PREFIX` | Opcional / Padrão | `team/` | Prefixo de chaves no bucket |
| `ADMIN_INITIAL_EMAIL` | Condicional (1º boot) | Vazio | E-mail do admin inicial se `admin_users` estiver vazia |
| `ADMIN_INITIAL_PASSWORD` | **Segredo (Condicional, 1º boot)** | Vazio | 12 caracteres a 72 bytes UTF-8; somente painel do Render |
| `ADMIN_INITIAL_NAME` | Opcional / Padrão | `Administrador NUPEE` | Nome do admin inicial |
| `PORT` | Injetada pelo Render | `8080` (`SERVER_PORT`) | Porta HTTP dinâmica do container |
| `SESSION_COOKIE_SECURE` | Opcional / Padrão | `true` | Obrigatório `true` sob HTTPS |
| `SESSION_COOKIE_SAME_SITE` | Opcional / Padrão | `lax` | Política `SameSite` compatível com proxy same-origin |
| `SESSION_TIMEOUT` | Opcional / Padrão | `30m` | Expiração por inatividade |
| `NUPEE_STORAGE_MAX_FILE_SIZE_BYTES` | Opcional / Padrão | `5242880` | Limite de upload (5 MiB) e envelope multipart |
| `DB_POOL_MIN_IDLE` / `MAX_SIZE` | Opcional / Padrão | `0` / `5` | Limites do pool HikariCP |
| `DB_POOL_IDLE_TIMEOUT_MS` / `MAX_LIFETIME_MS` | Opcional / Padrão | `120000` / `240000` | Encerramento preventivo antes do *scale-to-zero* do Neon |
| `DB_POOL_CONNECTION_TIMEOUT_MS` | Opcional / Padrão | `15000` | Margem de espera para retomada do compute no Neon |

### Produção — Cloudflare Pages

| Variável / Config | Classificação | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `BACKEND_ORIGIN` | Obrigatória (Pages Functions) | — | Origem HTTPS do backend no Render (somente esquema + host) |
| `VITE_API_BASE_URL` | Opcional (não definir em prod) | `""` | Manter vazia no Pages para usar rotas relativas `/api/*` |

---

## Limitações dos Planos Gratuitos

- **Render Free (hibernação e sessão em memória):** instâncias gratuitas hibernam após ~15 min sem tráfego, causando *cold start* (~30–50 s) na primeira requisição e descartando sessões HTTP em memória (`JSESSIONID`), exigindo novo login administrativo após hibernação ou redeploy.
- **Neon Free (`scale-to-zero`):** suspende a compute unit após ~5 min sem consultas (adicionando ~1–3 s ao primeiro acesso) e impõe limite mensal de horas de compute; por isso `keepalive-time` permanece em `0`.
- **Memória do container (512 MB RAM no Render Free):** processamento de imagens grandes (até `6000x6000` / 25 MP) ocorre em heap limitado por `-XX:MaxRAMPercentage=70.0`.
- **Persistência externa obrigatória:** filesystem local do container no Render é efêmero; persistência depende exclusivamente do Neon (banco) e do Cloudflare R2 (objetos). Em casos extremos (falha pós-commit na deleção, queda súbita entre `PutObject` e `COMMIT` ou `STATUS_UNKNOWN`), objetos órfãos podem restar no R2 sem corromper o banco.
- **Quotas Cloudflare R2 / Pages Functions:** R2 Free oferece 10 GB e milhões de operações mensais sem custo de egresso; Workers/Pages Functions Free limita a 100.000 invocações/dia (atenuado por `_routes.json` restringindo invocação apenas a `/api` e `/api/*` e `Cache-Control` imutável nas fotos).
- **Preview Deployments no Pages:** URLs aleatórias `<hash>.<projeto>.pages.dev` são bloqueadas se não constarem em `CORS_ALLOWED_ORIGINS` (pois `SecurityConfig` proíbe curingas `*`).

---

## Roteiro de Homologação Pós-Deploy

1. Acessar `GET https://<projeto>.pages.dev/api/health` e confirmar `200` com `{"status":"UP","service":"nupee-backend"}`.
2. Abrir `/`, `/login`, `/admin/institucional` e `/admin/equipe` diretamente e recarregar (`F5`) para confirmar carregamento da SPA sem invocar Functions.
3. Validar exibição dos dados institucionais e da equipe pública na landing page (`/`).
4. Realizar login em `/login` e inspecionar na aba Network os cabeçalhos de resposta de `POST /api/auth/login`: dois `Set-Cookie` distintos (`JSESSIONID` `HttpOnly; Secure; SameSite=Lax` e `XSRF-TOKEN` `Secure; SameSite=Lax`), sem `Domain` de terceiros.
5. Atualizar informações institucionais (`PUT /api/admin/institutional`) e confirmar persistência após recarregar a página.
6. Criar/editar integrante e realizar upload, substituição e exclusão de foto (`POST`/`DELETE /api/admin/team/{id}/photo`), verificando no bucket privado R2 a criação/remoção dos objetos em `team/<uuid>.jpg` e a entrega via `GET /api/public/media/team/{uuid}.jpg`.
7. Executar logout e confirmar que chamadas subsequentes a `/api/admin/**` retornam `401`.
8. Testar retomada após >5 minutos de inatividade (Neon *scale-to-zero*) e após hibernação do Render.

---

## Decisões Arquiteturais (ADRs)

- [ADR-0001 — Autenticação administrativa por sessão stateful do Spring Security com proteção CSRF](docs/adr/0001-autenticacao-sessao-spring-security-csrf.md)
- [ADR-0002 — Estratégia de armazenamento de imagens em produção via `PhotoStorageService`](docs/adr/0002-armazenamento-imagens-producao.md)
