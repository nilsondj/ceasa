# Fase 2 — Regras de Negócio: Módulo Lista de Casamento

> Décimo primeiro e **último** módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/12-lista-casamento-e-residuais.md](../data-model/12-lista-casamento-e-residuais.md)):
> o serviço tradicional de Lista de Casamento da Fast Shop — cabeçalho e itens da lista
> (`LSTCOBS`/`LSTCASAM`), fila de integração assíncrona com o site (`LSTSTATUS`), serviços vendidos
> vinculados a itens da lista (`FRSERV` quando `GTAB="LC"`), e as duas tabelas de catálogo
> consultadas durante a entrega — ficha de homologação de produto (`EFHPROD`) e código de barras
> (`ECADBAR`). Com este módulo, os **12 de 12 domínios de dados da Fase 1 têm cobertura de regras
> de negócio da Fase 2**.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Ciclo de Vida da Lista de Casamento (Cabeçalho e Itens) | [11a-lista-casamento-ciclo-vida.md](11a-lista-casamento-ciclo-vida.md) |
| Integração com o Site e Serviços Vinculados | [11b-lista-casamento-integracao-site-servicos.md](11b-lista-casamento-integracao-site-servicos.md) |
| Ficha de Homologação de Produto e Código de Barras | [11c-ficha-homologacao-codigo-barras.md](11c-ficha-homologacao-codigo-barras.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Saldo/bloqueio/extrato da lista hoje vivem num microsserviço externo, não em LSTCASAM
Descoberta arquitetural não capturada na Fase 1: a fonte de verdade atual para saldo, bloqueio e
extrato da Lista de Casamento é um serviço externo de "Gestão de Créditos" (GC), acessado via fila
de mensagens (`MQOperacaoGC`) — existe inclusive um arquivo inteiro (`ss_gan_gc_importa.prg`)
dedicado só a migrar dados históricos de `LSTCASAM`/`FRSAID` para esse serviço. Uma reescrita em
Java que modele `LSTCASAM` como fonte única de saldo reproduziria uma arquitetura já abandonada em
produção. Ver [11a](11a-lista-casamento-ciclo-vida.md).

### 🔴 Fila de status para o site marca "enviado" mesmo quando o envio falha, e o retry foi desativado de propósito
`GeraStatusAF()` marca `LSTSTATUS.ENVIADO='S'` sem checar o retorno do envio de XML — falhas de
rede/timeout são tratadas como sucesso. Existe uma fila de retry genérica no sistema, mas o código
**deleta explicitamente** as pendências desse tipo específico de evento em vez de reprocessá-las
(comentário no código: "não é mais utilizado"). Combinado com o expurgo cego de registros com mais
de 30 dias (que não verifica se foram de fato enviados), eventos de status de entrega podem se
perder silenciosamente sem o site jamais ser notificado. Ver
[11b](11b-lista-casamento-integracao-site-servicos.md).

### 🔴 Bug de SQL confirmado na rotina de encerramento manual de lista
`encerralst()` (fechamento manual de uma lista de casamento) contém um nome de coluna incorreto
(`NnUMaf` em vez de `NAF`), incompatibilidade de contagem de parâmetros, e um parêntese não
fechado — a rotina provavelmente falha ou nunca foi exercitada em produção como escrita. Ver
[11a](11a-lista-casamento-ciclo-vida.md).

### 🔴 Múltiplas funções de reconciliação/criação confirmadas como código morto
`F_CriaPedidoDev()` tem um comentário do próprio autor, deixado em uma migração de 2020, admitindo
que a função não tem mais nenhum chamador. `veriflst()`/`verifprodlst()` — a lógica mais completa
de reconciliação das notas R4/R5/D4/D5 encontrada em todo o código — também não tem nenhum
chamador localizado em toda a árvore de código-fonte pesquisada. Ver
[11a](11a-lista-casamento-ciclo-vida.md).

### 🔴 Workflow de aprovação da ficha de homologação é paralelo, não sequencial — qualquer aprovador pode agir a qualquer momento
As quatro aprovações (Comercial, Financeiro, Cadastro, Contábil) são gravadas por um único ponto de
menu que só verifica a qual grupo o usuário logado pertence — nenhuma aprovação exige que outra já
tenha sido concedida antes. O verdadeiro "gate" de vendibilidade não é um campo de status na
própria ficha — é a **criação do registro em `MAT`/`ECADMAT`**, que só acontece quando todas as
aprovações relevantes já existem. Sem esse registro, o produto simplesmente não aparece em nenhuma
tela de venda. Ver [11c](11c-ficha-homologacao-codigo-barras.md).

### 🔴 Bug confirmado no dígito verificador de EAN autogerado — mesmo padrão já visto no módulo Catálogo
`gera_ean()` usa `digean()`, uma função que o próprio código-fonte rotula como errada em
comentário — a versão corrigida `digean2()` existe ao lado, mas só é usada para validar EANs
coletados de produtos reais, não para os gerados internamente. Este é o **segundo caso confirmado**
nesta documentação do mesmo padrão de bug conhecido e documentado no código, porém não corrigido no
caminho de produção (o primeiro foi `digean()` em si, já achado no módulo Catálogo — aqui se
confirma que o problema nunca foi resolvido). Ver
[11c](11c-ficha-homologacao-codigo-barras.md).

### 🟡 Três rotinas de expurgo divergentes para a ficha de homologação, com rótulo de comentário errado
Existem três rotinas de expurgo distintas e não coordenadas: uma remove linhas de `EPREEAN` após
30 dias, outra remove `EFHPR_CP`+`EFHPROD` após **35 dias reais** (o comentário no código diz "10
dias" — bug de documentação confirmado dentro do próprio código-fonte), e uma terceira remove só
`EFHPROD` após 60 dias. Ver [11c](11c-ficha-homologacao-codigo-barras.md).

### 🟡 Refatoração "Golden Friday" removeu a consulta direta a LSTCASAM no PDV
Um comentário rastreável a um ticket específico (`CH0134311`) mostra grandes blocos de código
comentado no PDV (`caixa.prg`) que antes consultavam `LSTCASAM` item a item — substituídos por uma
checagem mais simples via `FCARPED->CLST`. Relevante para decidir qual comportamento (antigo ou
novo) replicar na reescrita. Ver [11a](11a-lista-casamento-ciclo-vida.md).

### 🟡 Cancelamento de serviço vinculado à lista não tem nenhuma regra especial
`Cancela_PosPago()` (cancelamento de serviço no PDV) trata um serviço vinculado a uma Lista de
Casamento (`GTAB="LC"`) exatamente como qualquer serviço avulso — nenhuma lógica especial verifica
o vínculo com a lista antes de cancelar. Ver
[11b](11b-lista-casamento-integracao-site-servicos.md).

### 🟡 Cálculo de cubagem para autorização de entrega parece código morto
Em `ganlib3.prg` (linhas ~1010-1018), o cálculo de `nM3`/cubagem para validar a autorização de
entrega de itens de Lista de Casamento reinicia as variáveis a cada iteração do laço e nunca as lê
depois — o resultado do cálculo parece nunca ser efetivamente usado. Ver
[11c](11c-ficha-homologacao-codigo-barras.md).

### 🟢 Confirmações e correções úteis
- **Hipótese da Fase 1 sobre `NTAB` refutada**: `NTAB="LC"` é uma marca permanente identificando
  uma venda de lista de casamento, não um placeholder substituído após a compra como a Fase 1
  supunha. Ver [11a](11a-lista-casamento-ciclo-vida.md).
- **Campo `LSTSTATUS->ORIGEM`**: o código de negócio usa `"E"` para indicar origem no site, não
  `"S"` como a Fase 1 havia documentado — nenhuma comparação a `"S"` foi encontrada em todo o
  repositório. Ver [11b](11b-lista-casamento-integracao-site-servicos.md).
- **`CODBAR` vs. `CBARRA` esclarecido com alta confiança**: `CODBAR` é o EAN comercial corrente;
  `CBARRA` é o EAN original do fabricante, preservado para EDI com fornecedor e para a tag fiscal
  do SAT/NFC-e — confirmado de forma independente pelo rótulo literal "EAN REGIME" na ferramenta de
  exportação. Ver [11c](11c-ficha-homologacao-codigo-barras.md).
- **`cadean.prg` não é uma rotina de validação** como a Fase 1 supunha — é uma ferramenta de
  exportação em lote para o sistema de inventário, filtrando apenas registros já `CVALID`. Ver
  [11c](11c-ficha-homologacao-codigo-barras.md).
- **A implementação real e mais completa do encadeamento fiscal R4→R5** foi rastreada até
  `ss_gan_remessa_lc.prg`, um arquivo fora do escopo original da Fase 1. Ver
  [11a](11a-lista-casamento-ciclo-vida.md).
- **`HAP_CON` (aprovação contábil) só é obrigatório quando o produto é elegível ao incentivo fiscal
  "Lei do Bem"** — condição calculada por `mp_bem_contabil()` a partir do NCM e vigência, não um
  flag arbitrário. Ver [11c](11c-ficha-homologacao-codigo-barras.md).

## O que isso significa para uma reescrita em Java

1. Investigar o contrato real do serviço externo de "Gestão de Créditos" antes de desenhar o
   modelo de saldo/bloqueio da Lista de Casamento em Java — não replicar `LSTCASAM` como fonte de
   verdade de saldo.
2. Corrigir deliberadamente a lacuna de confiabilidade da fila de integração com o site: confirmar
   o envio antes de marcar como enviado, e implementar retry real em vez de descarte silencioso.
3. Não portar `encerralst()`, `F_CriaPedidoDev()` nem `veriflst()`/`verifprodlst()` como estão —
   são código com bug confirmado ou sem nenhum chamador ativo; desenhar o fluxo de encerramento e
   reconciliação do zero a partir das regras documentadas, não do código legado quebrado.
4. Modelar o workflow de aprovação de ficha de homologação com uma máquina de estados real (que
   force a ordem, se for esse o requisito de negócio) em vez do padrão atual onde qualquer
   aprovador pode agir a qualquer momento sem dependência dos demais.
5. Usar `digean2()` (a versão corrigida) como única implementação de geração de EAN na reescrita —
   nunca portar `digean()`.
6. Unificar as três rotinas de expurgo de ficha de homologação em uma única política documentada e
   consistente, corrigindo o prazo real (35 dias, não os "10 dias" que o comentário do código
   afirma).

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg` e
`lcasam.prg` (~9.800 linhas), grep de declarações de função e pontos de escrita (`:=`, `replace`,
`add_rec`, `rec_lock`) por palavras-chave do sub-tema, seguido de leitura apenas do corpo das
funções candidatas — incluindo, quando necessário, arquivos fora da lista inicial de escopo da
Fase 1 que se revelaram essenciais durante a leitura (ex.: `ss_gan_gc_importa.prg`,
`ss_gan_remessa_lc.prg`). Toda regra cita a fonte; toda dedução sem confirmação explícita está
marcada **[INFERÊNCIA]**. Cada documento termina com uma lista de pontos que precisam de validação
humana antes de qualquer reescrita.
