# NUPEE Institucional

Repositório oficial da nova versão do site institucional e painel administrativo do **Núcleo de Pesquisa e Estudos em Endodontia (NUPEE)**.

> **Status atual:** estrutura inicial do monorepo (Issue #1). Banco de dados, autenticação e funcionalidades de negócio serão adicionados nas próximas entregas.

---

## Estrutura do Repositório

```text
nupee-institucional/
├── backend/          # API REST em Java 21 + Spring Boot (Maven)
├── frontend/         # SPA em React + TypeScript + Vite
├── .gitignore
├── LICENSE
└── README.md
```

---

## Pré-requisitos

- **Java 21 (LTS)** (`java -version`)
- **Node.js 20+** e **npm** (`node -v`, `npm -v`)
- *Observação:* o backend utiliza o **Maven Wrapper** (`mvnw` / `mvnw.cmd`), não sendo obrigatório ter o Maven instalado globalmente.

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

### Iniciar a aplicação

- **Windows:**
  ```powershell
  .\mvnw.cmd spring-boot:run
  ```
- **Linux / macOS:**
  ```bash
  ./mvnw spring-boot:run
  ```

A aplicação sobe por padrão em `http://localhost:8080` (com endpoint de verificação em `GET /api/health`).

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
