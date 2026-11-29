# Registo de Ponto · Balcão Agrícola (v12.0)

Versão profissional de alta concorrência, gestão rigorosa de férias e feriados multi-ano (Portugal + Pataias/Alcobaça + Garcia/Marinha Grande), registo exato do nome do PC no Sheets, alertas sonoros e visuais no Dashboard, modo offline resiliente e conformidade com o **Artigo 202.º do Código do Trabalho** — 100% compatível com o teu APK atual (sem recompilar nem instalar apps novas).

## Ficheiros incluídos

| Ficheiro | Onde publicar | Descrição |
|---|---|---|
| `Código.gs` | Google Apps Script (ligado ao Google Sheets) | Backend v12.0 (PC exato no Sheets, férias em dias úteis, feriados multi-ano, Telegram/Email profissionais, sem `ntfy`) |
| `index.html` | GitHub Pages (`balcaoagricola/ponto`) | App principal v12.0 (alertas sonoros + banners no topo do Dashboard, pré-visualização de dias úteis, offline automático) |
| `responder.html` | GitHub Pages (`balcaoagricola/ponto`) | Aprovação/recusa via Email e Telegram com detalhe de dias úteis e feriados |
| `sw.js` | GitHub Pages (`balcaoagricola/ponto`) | Service Worker offline (`v12.1`) |
| `logo.png` | GitHub Pages (`balcaoagricola/ponto`) | Logótipo HD recortado com fundo transparente (`1200x741` px) |
| `manifest.json` | GitHub Pages (`balcaoagricola/ponto`) | Manifesto PWA |
| `icon.svg` | GitHub Pages (`balcaoagricola/ponto`) | Ícone vetorial e favicon |

---

## Novidades da v12.0

### 1. Nome do PC Exato na Folha Google Sheets
- Ao picar num computador com nome configurado em **💻 Nome do PC** (ex.: `PC-CASA-LUIS`), aparece diretamente **`💻 PC-CASA-LUIS`** na folha do colaborador, no `HistoricoGeral`, no popup, no Telegram e no Email.
- O nome do PC é guardado em `localStorage` + `IndexedDB` (nunca se perde ao limpar cache parcial) e o botão continua **100% oculto em smartphones e na APK**.

### 2. Alertas em Tempo Real no Dashboard (dentro da APK, zero apps novas)
- **Com o Dashboard aberto (APK ou PC):** botão **`🔔 Alertas`** liga **avisos visuais no topo do ecrã + sinal sonoro (Web Audio) + vibração** sempre que entra uma picagem ou pedido novo, com atualização silenciosa a cada 30 s.
- **Com o ecrã bloqueado:** continuas a receber tudo instantaneamente pelo **Telegram** (já ligado, com botões de Aprovar/Recusar).
- Removida totalmente a opção/aviso `ntfy` do `🩺 Diagnóstico Geral` e da app.

### 3. Férias Rigorosas & Feriados Multi-Ano (2026, 2027, 2028, 2029+ automático)
- **Todos os feriados calculados matematicamente para qualquer ano futuro** (algoritmo de Páscoa Meeus/Jones/Butcher):
  - **13 Feriados Nacionais Obrigatórios** (incluindo Sexta-Feira Santa, Páscoa e Corpo de Deus).
  - **Pataias / Alcobaça:** `20 de Agosto` (Dia de São Bernardo — Feriado Municipal).
  - **Garcia / Marinha Grande:** `Quinta-Feira da Ascensão` (móvel: Páscoa + 39 dias — Feriado Municipal).
  - *(Opcional: defina `INCLUIR_CARNAVAL = true` nas Propriedades do Script se pretender incluir Carnaval).*
- **Contagem de Férias em Dias Úteis (Art. 238.º CT):** ao aprovar pedidos ou lançar férias, fins de semana e feriados da filial do colaborador **não são descontados** (nem marcados por cima), e o colaborador vê logo a estimativa de dias úteis no formulário antes de submeter.
- **Sincronização bidirecional + Viragem anual resiliente:** remover um dia de férias da folha devolve automaticamente o dia ao saldo; na passagem de ano (01/01 ou no primeiro dia útil caso o Google falhe a 01/01), o sistema transita o saldo automaticamente, preserva férias já agendadas para o ano novo e envia o resumo por Telegram e Email.
- Novo item no menu do Sheets: **`📅 Consultar Feriados (Ano Atual e Seguinte)`** + exibição do próximo feriado e saldo de férias no Dashboard.
- **Férias 100% automáticas com alteração manual possível (folha `Configuracoes`):**
  - **H · Dias Transpostos (Auto):** a 01/01 recebe o saldo da Col. K do ano anterior. Aviso automático (Telegram + Email) a 01/04, 23/04 e 01/05 sobre dias transpostos por gozar (prazo 30/04 — Art. 240.º CT). Nunca retira dias sozinho.
  - **I · Férias Gozadas/Marcadas (Auto):** conta os dias úteis marcados como Férias na folha do colaborador; um valor escrito à mão serve de base.
  - **J · Direito Férias (Auto):** 22 dias úteis/ano; no ano de admissão 2 dias por mês completo (máx. 20), pela Data de Admissão (Col. F). Escrever outro valor = **manual** (respeitado). Apagar a célula = volta ao automático. Menu **`🏖️ Repor Direito de Férias Automático`** para repor todos (com pré-visualização e confirmação).
  - **K · Férias por Gozar (Auto):** sempre `J + H − I`.

### 4. Offline à Prova de Falhas & Mensagens Profissionais
- **Fallback offline automático:** se a rede falhar ou o servidor não responder durante uma picagem num dispositivo já validado, a picagem é guardada automaticamente com a hora exata e sincronizada assim que a rede regressa (com ordenação cronológica automática na folha se chegar fora de ordem).
- **Pré-aquecimento e cache de GPS (10 min)** em smartphones para evitar falhas dentro de armazéns/lojas.
- **Todas as mensagens (Pop-ups, Telegram e Email)** revistas em PT-PT claro e profissional, com **escape HTML** para nunca falharem com caracteres especiais (`&`, `<`, `>`).

---

## Como publicar (sem mexer no APK)

1. **Google Apps Script:** abre **Extensões → Apps Script**, substitui `Código.gs`, guarda (`Ctrl+S`) e vai a **Implementar → Gerir implementações → ✏️ Editar → Versão: Nova versão → Implementar** *(mantém exatamente o mesmo URL do script!)*.
2. **GitHub Pages:** substitui na raiz do repositório `balcaoagricola/ponto` os ficheiros `index.html`, `responder.html`, `sw.js`, `logo.png`, `manifest.json` e `icon.svg`.
3. **Verificação rápida no Sheets:** no menu **⏱️ Ponto**, corre **🩺 Diagnóstico Geral do Sistema** e **📅 Consultar Feriados (Ano Atual e Seguinte)** para confirmar tudo operacional.
