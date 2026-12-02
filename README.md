# NUPEE Institucional

Repositório oficial da nova versão do site institucional e painel administrativo do **Núcleo de Pesquisa e Estudos em Endodontia (NUPEE)**.

> **Status atual:** estrutura inicial do monorepo (Issue #1), ambiente local com PostgreSQL via Docker Compose (Issue #2), `.env.example` e pipeline inicial de CI no GitHub Actions (Issue #3), e levantamento de pendências de conteúdo institucional para validação com o NUPEE (Issue #4). Integração JPA, migrations Flyway, autenticação e upload no backend serão implementados nas próximas entregas.

---

## Estrutura do Repositório

```text
nupee-institucional/
├── .github/
│   └── workflows/
│       └── ci.yml    # Pipeline de CI (backend e frontend)
├── backend/          # API REST em Java 21 + Spring Boot (Maven)
├── docs/
│   └── VALIDACAO_CONTEUDO_INSTITUCIONAL.md  # Checklist de validação com o NUPEE
├── frontend/         # SPA em React + TypeScript + Vite
├── uploads/          # Diretório local de fotos para desenvolvimento (arquivos ignorados no Git)
│   └── team/
├── .env.example      # Modelo de variáveis de ambiente para desenvolvimento
├── compose.yaml      # Infraestrutura local de desenvolvimento (PostgreSQL + volume persistente)
├── .gitignore
├── LICENSE
└── README.md
```

---

## Pré-requisitos

- **Java 21 (LTS)** (`java -version`)
- **Node.js 20+** e **npm** (`node -v`, `npm -v`)
- **Docker** e **Docker Compose** (`docker --version`, `docker compose version`)
- *Observação:* o backend utiliza o **Maven Wrapper** (`mvnw` / `mvnw.cmd`), não sendo obrigatório ter o Maven instalado globalmente.

---

## Banco de Dados e Armazenamento Local (Docker Compose)

O arquivo [compose.yaml](compose.yaml) prepara:
- Serviço **PostgreSQL (`postgres:16-alpine`)** para desenvolvimento local, com healthcheck via `pg_isready`.
- Volume nomeado **`nupee_postgres_data`** para persistência dos dados do banco entre reinicializações.
- Diretório local **`uploads/team/`** para armazenamento temporário de fotos no desenvolvimento, sem armazenar imagens no banco de dados.

> **Importante:** o diretório local `uploads/` destina-se **exclusivamente ao ambiente de desenvolvimento**. A estratégia de armazenamento de imagens em produção será definida conforme a arquitetura de hospedagem escolhida.

### 1. Configurar variáveis de ambiente locais

Copie o arquivo modelo `.env.example` para `.env` na raiz do projeto (`.env` é ignorado pelo `.gitignore` — não versione senhas reais) e ajuste o valor de `POSTGRES_PASSWORD`:

- **Windows (PowerShell):**
  ```powershell
  Copy-Item .env.example .env
  ```
- **Linux / macOS:**
  ```bash
  cp .env.example .env
  ```

Variáveis disponíveis em [.env.example](.env.example):

| Variável | Obrigatória | Padrão | Descrição |
| :--- | :---: | :---: | :--- |
| `POSTGRES_DB` | Sim | — | Nome do banco PostgreSQL de desenvolvimento |
| `POSTGRES_USER` | Sim | — | Usuário do banco PostgreSQL |
| `POSTGRES_PASSWORD` | Sim | — | Senha do usuário PostgreSQL |
| `POSTGRES_PORT` | Não | `5432` | Porta exposta no host para acesso ao PostgreSQL |
| `NUPEE_STORAGE_TEAM_DIR` | Não | `../uploads/team` | Diretório local de fotos da equipe. O padrão `../uploads/team` assume execução a partir de `backend/`; fora desse diretório, configure `NUPEE_STORAGE_TEAM_DIR` explicitamente |
| `NUPEE_STORAGE_MAX_FILE_SIZE_BYTES` | Não | `5242880` | Limite máximo de tamanho da foto em bytes (`5242880` = 5 MiB); ajusta também `spring.servlet.multipart` com margem adicional para o envelope multipart |
| `ADMIN_INITIAL_EMAIL` | Condicional | — | E-mail do administrador inicial criado apenas quando `admin_users` está vazia |
| `ADMIN_INITIAL_PASSWORD` | Condicional | — | Senha do administrador inicial (mínimo de 12 caracteres e máximo de 72 bytes UTF-8), convertida em hash BCrypt no seed |
| `ADMIN_INITIAL_NAME` | Não | `Administrador NUPEE` | Nome de exibição do administrador inicial criado pelo seed |
| `CORS_ALLOWED_ORIGINS` | Produção: Sim | `—` (`http://localhost:5173` apenas no perfil `local`) | Lista separada por vírgula de origens `http`/`https` válidas (sem curinga `*` nem barra final) para CORS com credenciais |
| `SESSION_COOKIE_SECURE` | Não | `true` (`false` apenas no perfil `local`) | Define flag `Secure` nos cookies de sessão e CSRF (obrigatório `true` quando `SameSite=none`) |
| `SESSION_COOKIE_SAME_SITE` | Não | `lax` | Política `SameSite` dos cookies de sessão e CSRF (`lax`, `strict` ou `none`) |
| `SESSION_TIMEOUT` | Não | `30m` | Tempo de expiração da sessão administrativa por inatividade |
| `SPRING_PROFILES_ACTIVE` | Local: `local` | — | Em desenvolvimento local HTTP, ative `local` explicitamente; nunca ative `local` em produção |

### 2. Iniciar o PostgreSQL

```bash
docker compose up -d
```

### 3. Verificar se o banco está saudável

```bash
docker compose ps
```

A coluna `STATUS` do serviço `postgres` deve exibir `(healthy)`. Para inspecionar o healthcheck em detalhes:

```bash
docker inspect --format='{{json .State.Health}}' nupee-postgres-dev
```

### 4. Parar os containers mantendo os dados persistidos

```bash
docker compose down
```

O comando `docker compose down` remove o container e a rede, **preservando o volume `nupee_postgres_data`** e o diretório `uploads/`. Ao executar `docker compose up -d` novamente, todos os dados permanecem intactos.

### 5. Remover os dados conscientemente (reset completo)

> **Atenção:** o comando abaixo apaga permanentemente o volume Docker (`nupee_postgres_data`), destruindo todos os dados do banco local.

```bash
docker compose down -v
```

---

## Executando o Backend

Entre na pasta `backend/`:

```bash
cd backend
```

### Rodar os testes (JUnit 5)

- **Windows (PowerShell / CMD):**
  ```powershell
  .\mvnw.cmd test
  ```
- **Linux / macOS:**
  ```bash
  ./mvnw test
  ```

### Iniciar a aplicação (desenvolvimento local)

O padrão de `application.yml` assume **produção segura** (`SESSION_COOKIE_SECURE=true` e nenhuma origem CORS liberada por padrão). Para rodar localmente em HTTP com o frontend Vite (`http://localhost:5173`), ative explicitamente o perfil `local`:

- **Windows (PowerShell):**
  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
  ```
- **Linux / macOS:**
  ```bash
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
  ```

Também é possível ativar via variável de ambiente `SPRING_PROFILES_ACTIVE=local`. A aplicação sobe por padrão em `http://localhost:8080` (com endpoint de verificação em `GET /api/health`).

### Variáveis obrigatórias e recomendadas em produção (deploy)

Não ative o perfil `local` nem `prod` com origens `localhost` em produção. Configure explicitamente:
- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
- `ADMIN_INITIAL_EMAIL` e `ADMIN_INITIAL_PASSWORD` (entre 12 caracteres e 72 bytes UTF-8; usada apenas quando `admin_users` estiver vazia, em bootstrap de instância única)
- `CORS_ALLOWED_ORIGINS` com a(s) origem(ns) HTTPS exata(s) do frontend (ex.: `https://nupee.edu.br`, sem `*` nem barra final)
- `SESSION_COOKIE_SECURE=true` (padrão; obrigatório para `SameSite=none`)
- `SESSION_COOKIE_SAME_SITE=lax` (ou `none` quando frontend e backend estiverem em sites distintos sobre HTTPS) e `SESSION_TIMEOUT=30m`
- `NUPEE_STORAGE_TEAM_DIR` apontando para o diretório persistente de fotos (conforme ADR-0002)

---

## Executando o Frontend

Entre na pasta `frontend/`:

```bash
cd frontend
```

### Instalar dependências

```bash
npm install
```

### Iniciar servidor de desenvolvimento

```bash
npm run dev
```

A aplicação fica disponível em `http://localhost:5173`.

### Verificação de tipos e build de produção

```bash
npm run typecheck
npm run build
```

> **Nota para Windows PowerShell:** se a política de execução de scripts do PowerShell bloquear `npm`, execute usando `npm.cmd` (por exemplo: `npm.cmd run build`).

---

## Decisões Arquiteturais (ADRs)

Os registros de decisão arquitetural ficam documentados em `docs/adr/`:

- [ADR-0001 — Autenticação administrativa por sessão stateful do Spring Security com proteção CSRF](docs/adr/0001-autenticacao-sessao-spring-security-csrf.md)
- [ADR-0002 — Estratégia de armazenamento de imagens em produção via `PhotoStorageService`](docs/adr/0002-armazenamento-imagens-producao.md)
