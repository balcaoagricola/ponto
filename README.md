# Registo de Ponto · Balcão Agrícola (Backend v12.41 · Web v12.57 · APK v12.49)

Sistema digital de registo de ponto e gestão de assiduidade de alta concorrência, gestão rigorosa de férias e feriados multi-ano (Portugal + Pataias/Alcobaça + Garcia/Marinha Grande), registo exato do nome do PC no Sheets, alertas sonoros e visuais no Dashboard, edição completa da ficha de colaboradores no Painel de Gestão, modo offline resiliente e conformidade com o **Artigo 202.º do Código do Trabalho** — 100% compatível com PC, Tablet, Smartphone e APK.

## Ficheiros incluídos

| Ficheiro | Onde publicar | Descrição |
|---|---|---|
| `Código.gs` | Google Apps Script (ligado ao Google Sheets) | Backend `v12.41` (picagens imediatas + `HistoricoGeral`/Telegram/FCM em tempo real, fila resiliente 5 tentativas + guardião 5 min, férias multi-ano) |
| `index.html` | GitHub Pages (`balcaoagricola/ponto`) | App principal `v12.57` (PIN rápido + Biometria APK, GPS indoor inteligente, modo offline blindado, Painel de Gestão completo) |
| `responder.html` | GitHub Pages (`balcaoagricola/ponto`) | Aprovação/recusa via Email e Telegram protegida por token único com detalhe de dias úteis e feriados |
| `sw.js` | GitHub Pages (`balcaoagricola/ponto`) | Service Worker offline + Web Push FCM (`ponto-balcao-agricola-v12.57`) |
| `notif-icon.png` | GitHub Pages (`balcaoagricola/ponto`) | Ícone Ultra HD (`1024x1024`) otimizado para notificações Windows/Browser |
| `logo.png` | GitHub Pages (`balcaoagricola/ponto`) | Logótipo HD recortado com fundo transparente (`1200x741` px) |
| `manifest.json` | GitHub Pages (`balcaoagricola/ponto`) | Manifesto PWA |
| `icon.svg` | GitHub Pages (`balcaoagricola/ponto`) | Ícone vetorial e favicon |
| `Manual_Sistema_de_Ponto_Balcao_Agricola.pdf` | Distribuição interna / arquivo | Manual completo ilustrado para Colaboradores e Gerência |
| `Declaracao_Informacao_RGPD_Sistema_de_Ponto_Gaspar_Novo.pdf` | Distribuição interna / RH | Informação RGPD (Art. 13.º) & Declaração de Tomada de Conhecimento em duplicado |

---

## Principais Funcionalidades (v12.28)

### 1. Gestão Completa de Colaboradores no Painel de Gestão
- **👤➕ Novo Colaborador:** cria ficha pessoal completa (`Nome e Apelido`, PIN, filial `PATAIAS`/`GARCIA`, e-mail, data de admissão, CC/Residência, NIF, NISS, telemóvel, nacionalidade e morada) e folha individual formatada.
- **👤✏️ Editar Colaborador:** permite atualizar diretamente na app o PIN, filial, e-mail, data de admissão, **Nova Data Entrada (Pós-Baixa >30 dias)**, direito de férias (automático ou manual) e ficha pessoal, com recálculo imediato de férias, registo em auditoria (`HistoricoGeral`) e notificação à gerência.
- **👤⛔ Desativar Colaborador:** passa a `INATIVO` bloqueando o PIN imediatamente e preservando 100% do histórico legal.

### 2. Nome do PC Exato & Segurança em Postos Partilhados
- Ao picar num computador com nome configurado em **💻 Nome deste PC** (ex.: `PC-PATAIAS-GERENTE`), aparece diretamente na folha do colaborador, no `HistoricoGeral`, no popup, no Telegram e no Email.
- Em PCs partilhados, o formulário **Comunicar à Gerência** não pré-preenche o e-mail do utilizador anterior e limpa todos os campos após envio.
- O nome do PC é guardado em `localStorage` + `IndexedDB` e o botão continua **100% oculto em smartphones e na APK**.

### 3. Alertas em Tempo Real no Dashboard (PC & APK)
- Botão **`🔔 Alertas`** liga avisos visuais no topo do ecrã, notificações nativas, sinal sonoro e vibração a cada 15s para novas picagens e pedidos — mesmo fora do Dashboard.
- Com o ecrã bloqueado, o **Telegram** e o **Email** entregam tudo instantaneamente com botões de **✅ Aprovar / ❌ Recusar** em 1 toque.

### 4. Férias Rigorosas & Feriados Multi-Ano Exatos por Filial
- **Feriados calculados matematicamente para qualquer ano futuro** (algoritmo de Páscoa Meeus/Jones/Butcher):
  - **13 Feriados Nacionais Obrigatórios** (incluindo Sexta-Feira Santa, Páscoa e Corpo de Deus).
  - **Pataias / Alcobaça:** `20 de Agosto` (Dia de São Bernardo — Feriado Municipal).
  - **Garcia / Marinha Grande:** `Quinta-Feira da Ascensão` (móvel: Páscoa + 39 dias — Feriado Municipal).
  - Pré-visualização no formulário **filtrada automaticamente pela filial do colaborador selecionado**, alinhada a 100% com o backend.
- **Férias 100% automáticas em `Configuracoes` (Colunas G a K):**
  - **G · Nova Data Entrada (Pós-Baixa):** regresso de baixa prolongada (>30 dias) — Art. 239.º, n.º 6 CT.
  - **H · Dias Transpostos (Auto):** transição automática a 1 de janeiro + avisos antes do prazo legal de 30 de abril (Art. 240.º CT).
  - **I · Férias Gozadas/Marcadas (Auto):** sincronização bidirecional com a folha do colaborador.
  - **J · Direito Férias (Auto):** 22 dias úteis/ano (ou 2 dias/mês completo até máx. 20 no 1.º ano / pós-baixa), respeitando exceções manuais.
  - **K · Férias por Gozar (Auto):** sempre `J + H − I`.

### 5. Alta Concorrência, Modo Offline & Conformidade Legal (Art. 202.º CT)
- Secção crítica ultracurta no servidor + fila diferida (`picagem_diferida`) para nunca devolver "Servidor ocupado" mesmo com toda a equipa a picar ao mesmo tempo.
- Modo offline automático (`localStorage` + `IndexedDB`) com preservação da hora exata e deduplicação por `idUnico`.
- `HistoricoGeral` protegido como prova legal imutável + registo imediato na picagem + fila de segundo plano (`processarJobs` + guardião `vigiarFilaJobs_` de 5 em 5 min, até 5 tentativas e registo `ERRO_FILA` em caso de falha definitiva) + backups diários automáticos no Google Drive (retenção de 15 dias) e sinal de vida diário `SISTEMA_OK`.

---

## Como publicar (sem mexer no APK)

1. **Google Apps Script:** abre **Extensões → Apps Script**, substitui `Código.gs`, guarda (`Ctrl+S`) e vai a **Implementar → Gerir implementações → ✏️ Editar → Versão: Nova versão → Implementar** *(mantém exatamente o mesmo URL do script!)*.
2. **GitHub Pages:** substitui na raiz do repositório `balcaoagricola/ponto` os ficheiros `index.html`, `sw.js`, `README.md` e `Manual_Sistema_de_Ponto_Balcao_Agricola.pdf`.
3. **Verificação rápida no Sheets:** no menu **⏱️ Ponto**, corre **🩺 Diagnóstico Geral do Sistema**.
