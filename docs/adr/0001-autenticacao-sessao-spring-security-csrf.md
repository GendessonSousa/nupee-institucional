# ADR-0001 — Autenticação administrativa por sessão stateful do Spring Security com proteção CSRF

- **Status:** Aceito e consolidado (topologia de produção definida na Issue #22 com proxy *same-origin* no Cloudflare Pages Functions)
- **Data:** 2026-12-02 (atualizado na Issue #22)
- **Issue relacionada:** #14 (base para #15, #16, #19 e #22)

---

## Contexto

O sistema NUPEE Institucional é um monólito modular em **Java 21 + Spring Boot 4.2.0** (Spring Data JPA, Flyway e PostgreSQL) integrado a uma SPA em **React 19 + TypeScript + Vite**.

No estado atual do projeto:
- A tabela `admin_users` e a entidade `AdminUser` (com `email`, `password_hash` e `active`) já existem no backend.
- Os endpoints administrativos (`/api/admin/institutional` e `/api/admin/team/**`) já estão implementados, porém permanecem temporariamente abertos até a entrega da **Issue #15**.
- O frontend ainda não possui cliente HTTP nem autenticação integrada, e ainda não há configuração de CORS no backend.
- A topologia definitiva de hospedagem em produção (domínio único com proxy reverso, subdomínios do mesmo site ou origens distintas entre frontend e backend) ainda **não foi definida** e será consolidada na **Issue #22**.

---

## Problema e motivação

O painel administrativo destina-se a um núcleo reduzido de administradores responsáveis por editar informações institucionais e gerenciar integrantes e fotos da equipe. Não há cadastro público de contas nem necessidade de integração com provedores externos de identidade no MVP.

É necessário definir uma estratégia de autenticação para a Issue #15 que:
1. Proteja `/api/admin/**` e `/api/auth/me` com simplicidade operacional, mitigação de exfiltração do identificador de sessão e proteção contra CSRF.
2. Permita revogação imediata no logout e bloqueio efetivo de usuários desativados (`active = false`).
3. Evite expiração abrupta durante preenchimento de formulários longos no painel.
4. Seja compatível com a incerteza atual sobre a topologia final de deploy (Issue #22).

---

## Alternativas consideradas

### Alternativa A — JWT armazenado em cookie `HttpOnly` (descartada para o MVP)
- **Descrição:** emitir um JWT assinado no login e armazená-lo em cookie `HttpOnly`, validando a assinatura em um filtro customizado a cada requisição.
- **Motivos para descarte no MVP:**
  - **Proteção CSRF continua necessária:** por trafegar automaticamente em cookies, continua vulnerável a CSRF e exige camada de proteção equivalente à de sessão.
  - **Complexidade de revogação:** um JWT puramente stateless permanece válido até expirar, mesmo após `/api/auth/logout` ou desativação do administrador (`AdminUser.active = false`), exigindo *blocklist* ou consulta constante ao banco (anulando o ganho stateless).
  - **Complexidade de renovação:** tokens curtos obrigam a implementar fluxo de *refresh token* (armazenamento, rotação, revogação e tratamento de concorrência no frontend) para não interromper edições administrativas; tokens longos ampliam a janela de exposição em caso de comprometimento.
  - **Custo de implementação:** exige adicionar bibliotecas JWT, gerenciar segredo/rotação de chaves e manter código customizado de filtro/autenticação sem ganho prático para um único backend administrativo pequeno.

*(Nota: armazenamento de tokens em `localStorage` ou `sessionStorage` também é descartado por expor credenciais diretamente a ataques XSS.)*

### Alternativa B — Sessão stateful do Spring Security com cookie de sessão e proteção CSRF (escolhida)
- **Descrição:** utilizar autenticação baseada em sessão gerenciada nativamente pelo Spring Security, com cookie de sessão `HttpOnly` e proteção CSRF integrada para a SPA React.

---

## Decisão

Adotar **sessão stateful com Spring Security** para a autenticação administrativa do MVP na Issue #15, com as seguintes definições obrigatórias:

1. **Sessão stateful com Spring Security:** gerenciar o `SecurityContext` no servidor por meio de sessão HTTP padrão no MVP, com janela deslizante (*sliding expiration*) por inatividade durante o uso do painel.
2. **Armazenamento da sessão no MVP e evolução possível:** utilizar **sessão em memória** na instância única do MVP. O uso de **Spring Session JDBC** apoiado no PostgreSQL já existente fica registrado apenas como **evolução possível** (caso haja necessidade de sobreviver a reinícios ou escalar para múltiplas instâncias), **não** sendo requisito atual do MVP.
3. **Política do cookie de sessão e escopo da proteção contra XSS:**
   - `HttpOnly=true` (obrigatório): impede apenas a leitura direta do cookie de sessão via JavaScript (`document.cookie`), reduzindo o risco de roubo/exfiltração do identificador de sessão.
   - **Limitação explícita do `HttpOnly` contra XSS:** `HttpOnly` **não** é uma proteção completa contra XSS. Se um script malicioso for executado na origem legítima da aplicação, ele continuará podendo realizar requisições autenticadas em nome do usuário no próprio navegador (aproveitando o envio automático do cookie de sessão e podendo ler o cookie `XSRF-TOKEN` na mesma origem). Portanto, a mitigação de XSS continua dependendo das defesas da aplicação (escape padrão do React, não injeção de HTML arbitrário, validação de entradas e políticas HTTP adequadas).
   - `Secure=true` obrigatório em produção sob HTTPS.
   - `SameSite=Lax` como padrão inicial, **sujeito à topologia final** definida na Issue #22.
4. **Proteção CSRF habilitada e separação de responsabilidades dos cookies:**
   - A proteção CSRF permanecerá **habilitada** para endpoints mutantes (`POST`, `PUT`, `PATCH`, `DELETE`), integrada à SPA via `CookieCsrfTokenRepository.withHttpOnlyFalse()` e manipulador adequado ao Spring Security 7.
   - **Papel distinto de cada cookie (não confundir):**
     - **Cookie de sessão (ex.: `JSESSIONID`):** carrega exclusivamente o identificador da sessão autenticada; possui `HttpOnly=true`, é gerenciado apenas entre navegador e servidor e **nunca** é lido pelo JavaScript da SPA.
     - **Cookie CSRF (ex.: `XSRF-TOKEN`):** carrega apenas o token anti-CSRF, possui `HttpOnly=false` **propositalmente** para que a SPA na mesma origem autorizada possa lê-lo e reenviá-lo no cabeçalho HTTP `X-XSRF-TOKEN` nas requisições mutantes; ele **não** autentica o usuário sozinho, e um site malicioso de outra origem não consegue ler seu valor para forjar o cabeçalho.
5. **Hash de senhas:** utilizar `BCryptPasswordEncoder` para armazenar e validar senhas na tabela `admin_users` (incluindo o seed administrativo inicial previsto na Issue #15).
6. **Logout e bloqueio de administrador desativado (`AdminUser.active = false`):**
   - `POST /api/auth/logout` deve invalidar a sessão no servidor, limpar o `SecurityContext` e expirar o cookie de sessão no navegador.
   - Alterar `AdminUser.active` para `false` no banco de dados **não** revoga automaticamente sessões HTTP já ativas em memória. Por isso, a implementação da **Issue #15** deverá verificar o estado ativo do administrador nas requisições autenticadas (invalidando a sessão e negando o acesso caso `active = false`) **ou** implementar invalidação explícita das sessões associadas à conta. Para o MVP, a **validação do estado da conta nas requisições autenticadas** é a alternativa inicial preferencial por sua simplicidade e ausência de acoplamento adicional ao registro de sessões.
7. **CORS restrito:** quando frontend e backend operarem em origens distintas (como em dev local sem proxy reverso ou se houver deploy separado), configurar CORS permitindo exclusivamente as origens explícitas configuradas por variável de ambiente, com `allowCredentials=true` (nunca utilizando `*` com credenciais) e liberação dos cabeçalhos necessários (incluindo `X-XSRF-TOKEN`).

---

## Justificativas

- O Spring Security fornece nativamente ciclo de sessão, proteção contra fixação de sessão, `BCryptPasswordEncoder`, logout com invalidação real e proteção CSRF, reduzindo código artesanal crítico em segurança.
- A revogação é imediata no logout no servidor, e a verificação do estado `AdminUser.active` nas requisições autenticadas (alternativa inicial preferencial para o MVP) garante o bloqueio efetivo de contas desativadas sem necessidade de infraestrutura extra como Redis.
- A renovação por inatividade evita perda de sessão enquanto o administrador redige textos institucionais no painel.
- A separação explícita entre cookie de sessão (`HttpOnly`) e cookie CSRF (`XSRF-TOKEN` + cabeçalho `X-XSRF-TOKEN`) mitiga a exfiltração direta do identificador de sessão via JavaScript e protege contra falsificação entre sites (CSRF), complementando — sem substituir — as defesas contra XSS na origem da aplicação.

---

## Consequências

### Positivas
- Menor complexidade de implementação e manutenção na Issue #15 e nos clientes frontend (Issues #16 e #19).
- Nenhuma dependência adicional de biblioteca JWT ou gestão de rotação de segredos de assinatura.
- Revogação imediata de sessão no logout e bloqueio confiável de contas desativadas mediante checagem de `AdminUser.active` nas requisições autenticadas (ou invalidação explícita de sessões).
- Caminho evolutivo simples para persistência de sessão (`spring-session-jdbc`) no PostgreSQL já existente, se necessário no futuro.

### Negativas
- Sessão em memória é perdida quando o processo do backend reinicia (ex.: redeploy), exigindo novo login administrativo no MVP.
- Limita execução stateless horizontal sem sessão compartilhada ou afinidade (*sticky sessions*) caso o backend venha a usar múltiplas réplicas.
- Em topologias *cross-site* (domínios distintos entre frontend e backend), cookies com `SameSite=None; Secure` podem sofrer restrições de *third-party cookies* em alguns navegadores.
- A validação de `AdminUser.active` a cada requisição autenticada implica uma consulta leve ao banco (ou cache de curta duração) enquanto não houver invalidação explícita por evento/registro de sessão.

---

## Premissas e pontos pendentes

### Já decidido (diretriz para #15 e consolidado na Issue #22)
- Autenticação via sessão stateful do Spring Security com cookie `HttpOnly`, `BCryptPasswordEncoder`, CSRF habilitado para a SPA, logout invalidando a sessão no servidor, verificação de `AdminUser.active` nas requisições autenticadas como estratégia do MVP, sessão em memória para o MVP e CORS restrito às origens autorizadas.
- **Topologia final de produção (Issue #22):** frontend publicado no **Cloudflare Pages** com proxy reverso em **`frontend/functions/api/[[path]].ts`** (`/api` e `/api/*` via `_routes.json`) encaminhando para o backend Docker no **Render Free**. Como navegador, frontend e `/api` permanecem na **mesma origem** (`*.pages.dev`), a solução preserva `JSESSIONID` (`HttpOnly=true`, `Secure=true`, `SameSite=Lax`) e `XSRF-TOKEN` (`HttpOnly=false`, `Secure=true`, `SameSite=Lax`, repassados individualmente via `Headers.getSetCookie()` + `append()`), sem exigir domínio próprio nem cookies *third-party*.
- **Configuração complementar aplicada no backend:** `server.forward-headers-strategy: native` em `application.yml` e `CORS_ALLOWED_ORIGINS` apontando para a origem HTTPS exata do Cloudflare Pages para validar o `Origin` encaminhado pelo proxy.

### Pendente apenas de homologação operacional
- Validar em ambiente publicado real (Cloudflare Pages + Render) o repasse de múltiplos `Set-Cookie` pelo edge, a política exata de `CORS_ALLOWED_ORIGINS` e o comportamento esperado de expiração das sessões em memória após hibernação do plano gratuito do Render.
