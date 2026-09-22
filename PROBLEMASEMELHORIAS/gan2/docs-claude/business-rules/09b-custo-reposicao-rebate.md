# Domínio: Custo de Reposição (entrada) e Rebate de Fornecedor

> Engenharia reversa de regras de negócio (não modelo de dados) a partir do código-fonte xHarbour/Harbour
> do GAN (Fast Shop). Escopo: `EC_ERE`/`ECREPOS`/`ECREPOSUF` (custo de reposição, do lado da **entrada**
> de mercadoria) e `ECREBATE`/`ECREBPOS` (rebate de fornecedor). Fonte de dados já mapeada em
> `docs-claude/data-model/02-fiscal-entrada-edi-compras.md` (seções EC_ERE, ECREBATE, ECREBPOS, ECREPOS,
> ECREPOSUF). O cálculo de custo de reposição em si (fórmulas, variantes AVP/BNF/retido, motor
> `rcusto.prg`/`rpreco.prg`, consumo via `RetCustoReposicao()`) já está documentado em detalhe em
> `docs-claude/business-rules/06c-custo-reposicao-preco.md` **do ponto de vista do produto/preço** — este
> documento não duplica essas fórmulas, apenas referencia e complementa com a perspectiva de
> entrada/EC_ERE/ECREPOSUF (alimentação, "Custo por Filial") e cobre integralmente o domínio de **rebate
> de fornecedor**, que 06c não tratou.
>
> Convenção: toda regra cita `arquivo.prg:linha`. Trechos deduzidos sem confirmação literal no código
> estão marcados **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.
>
> **Achado central do escopo**: o rebate de fornecedor no GAN não é um sistema único — é **dois motores
> que coexistem**. O motor legado (`ECREBATE`/`ECREBPOS`, telas `reb_pre`/`reb_pos` em `gan_23f.prg`)
> continua vivo para (a) "rebate de preço" negociado antes da compra, (b) posições retroativas lançadas
> em lote e (c) consulta de rebate aplicável **na formação do preço mínimo de compra** (`pr_ped.prg`).
> Mas a apuração de rebate **no momento da venda/devolução ao cliente final** (`valor_rebate()`,
> `ganlib5.prg:443`) foi migrada em 2021 (projeto "Premium Seller", PPM561) para um esquema Oracle
> paralelo, **fora do escopo desta Fase 1** (`RB_FICHA_REBATE`, `RB_CONTA`, `RB_FICHA_REBATE_ITEM`,
> `RB_FICHA_REBATE_UF`, `RB_FICHA_REBATE_TABELA_APL/NAPL/LANC`, `RB_CAMPANHA`) — ela **não lê nem grava**
> `ECREBATE`/`ECREBPOS`. Isso tem implicação direta para quem for redesenhar o domínio em Java: reescrever
> apenas `ECREBATE`/`ECREBPOS` cobre o rebate "de compra", não o rebate "de venda" (que é hoje o fluxo
> ativo e mais complexo). Também descobrimos que `rot_medmovel.prg`, citado na Fase 1 como candidato,
> **não toca nenhuma tabela do escopo** — ver seção dedicada abaixo.

---

## 1. Como `EC_ERE` é alimentada, e sua relação com `ECREPOS`/`ECREPOSUF`

O cálculo de custo em si (fórmulas de `nVl_Cus`, `nVl_Cus_AVP`, `nVl_Cus_C_ICMS_BNF` etc.) está em
`06c-custo-reposicao-preco.md`. Aqui documentamos apenas a **alimentação** de `EC_ERE`, que não estava
coberta lá.

- `EC_ERE` é populada fora de `rcusto.prg`/`rpreco.prg` — os dois motores **leem** `EC_ERE`, não a
  escrevem a partir de `ERENT`/`ERECOMP` diretamente no mesmo processo (com a exceção de `rpreco.prg`,
  que segundo 06c reconstrói o histórico via `JOIN` SQL direto de `erent`/`erecomp`, sem depender do
  arquivo `EC_ERE`).
- `rcusto_ec_ere.prg` (arquivo pequeno, 97 linhas, lido por inteiro) é uma rotina de **replicação/migração**
  de um DBF local `ec_ere` (gerado por outro processo, fora do escopo lido) para a tabela Oracle `ec_ere`,
  filial a filial ou por UF (parâmetro `cUF`) (`rcusto_ec_ere.prg:14-35`). Ela roda **apenas se
  `rcusto.xhb` não estiver em execução** (`IsRunning("rcusto.xhb")`, `rcusto_ec_ere.prg:20-23`) e **não
  roda em produção aos domingos** se a régua `_RCUSTO_DOMINGO` estiver ativa
  (`rcusto_ec_ere.prg:25-28`, mesma régua usada por `rcusto.prg`, documentada em 06c). Mensagem literal:
  **"RCusto em execucao, processamento abortado"** e **"DBF/indice da EC_ERE inexistente, processamento
  abortado"** (`rcusto_ec_ere.prg:21,32`).
- A replicação é feita via `INSERT ALL ... SELECT 1 FROM DUAL` em lotes de até 7 registros por `INSERT`
  e commit a cada 1000 linhas (`rcusto_ec_ere.prg:66-90`) — um padrão de *bulk insert* multi-linha típico
  de migração DBF→Oracle, não um `INSERT` transacional por registro.
- Isso confirma a nota já registrada em `06c` sobre `rcusto.prg` copiar `ec_ere` "para não causar
  indisponibilidade": existe todo um pipeline de replicação (`rcusto_ec_ere.prg` + a cópia interna de
  `rcusto.prg:152-192`) só para manter `EC_ERE` populada sem travar a tabela em uso durante o cálculo
  de custo — **[INFERÊNCIA]**: sinal de que `EC_ERE`, apesar de estruturalmente parecer uma tabela de
  staging, é tratada operacionalmente como algo caro/sensível de atualizar em Oracle (grandes volumes,
  ou índices pesados).

### "Custo por Filial" (RFS37004) — regra exata de quando `RUFIL` é preenchido

A Fase 1 já registrava a suspeita de que a granularidade de `ECREPOSUF` variava conforme configuração.
Confirmado com precisão em `rcusto.prg`:

```
lCusto_por_Filial := ecreposuf->RUFIL $ Regua("_FILCUSTOREP_EXC")   // rcusto.prg:622,1507,2065
```

Ou seja, **a decisão não é um único flag global "ligado/desligado"** — é avaliada **registro a registro**
de `ECREPOSUF`: o campo `RUFIL` daquele registro é comparado contra uma lista de filiais-exceção guardada
na régua `_FILCUSTOREP_EXC` (string com filiais separadas, ex. `"14_63_..."`). Se a filial do registro
estiver nessa lista, aquele produto+UF+filial específico passa a ter custo granular por filial; caso
contrário, o custo permanece agregado por UF (sem filial). Consequências:

- Uma mesma UF pode ter **registros mistos** em `ECREPOSUF`: alguns com `RUFIL` preenchido (filiais da
  lista de exceção) e outros com `RUFIL` vazio (demais filiais da mesma UF, consolidadas). A chave
  efetiva de `ECREPOSUF`, portanto, **não é uniformemente `RUCOD+RUF` nem uniformemente
  `RUCOD+RUF+RUFIL`** — varia linha a linha conforme a régua. Isso é crítico para quem for desenhar a
  chave primária em Java/Oracle novo: a modelagem correta é `RUCOD+RUF+COALESCE(RUFIL,'')`, tratando
  "filial vazia" como um valor de negócio válido (agregado), não como ausência de dado.
- Há uma guarda simétrica para não contar em dobro: ao processar `EC_ERE` para produtos/UFs **fora** da
  lista de exceção, o laço pula explicitamente entradas de filiais que **estão** na lista de exceção
  quando não estiver no modo por-filial: `IF !(ec_ere->REFIL $ Regua("_FILCUSTOREP_EXC") .AND.
  !lCusto_por_Filial)` (`rcusto.prg:649`) — leitura: processa a entrada **a menos que** ela pertença a uma
  filial de exceção estando fora do modo por-filial (o que indicaria que essa entrada já foi/será tratada
  por outro laço, o "por filial").
- A consulta que decide se `ECADREP` (tabela consumida em tempo real por `RetCustoReposicao()`, ver 06c)
  usa a granularidade por filial replica a mesma condição: `IF lCusto_por_Filial THEN cSQL_ECREPOSUF +=
  "AND RUFIL = ?" ELSE cSQL_ECREPOSUF += "AND nvl(RUFIL,'  ') = '  '"` (`rcusto.prg:1184-1187`) — o uso
  explícito de `NVL(...,'  ')` no ramo "sem filial" confirma que `RUFIL` pode ser `NULL` em Oracle (não
  apenas espaços), outro detalhe relevante para a modelagem da chave em um schema novo.
- Fonte adicional: `rcusto.prg:612-649` (passe por UF, decisão de `lCusto_por_Filial` por registro),
  `rcusto.prg:1169-1195` (replicação condicional para `ECADREP`), comentários `RFS37004 - REQ.01 - Custo
  por Filial - Herman - 03/2020` espalhados por `rcusto.prg`.

**[INFERÊNCIA]**: o propósito de negócio de restringir a granularidade por filial a uma lista de exceção
(em vez de aplicar a todas as filiais) é evitar explosão de linhas em `ECREPOSUF` (produto × UF × filial
para todas as ~60+ filiais seria muito mais caro de manter do que produto × UF) — provavelmente só as
filiais com "regime especial" (ex.: o CDPB documentado em 06c, ou centros de distribuição com ICMS
diferenciado) precisam de custo por filial; as demais compartilham o custo por UF.

---

## 2. `rot_medmovel.prg` — não pertence a este domínio (achado de escopo)

A Fase 1 listava `rot_medmovel.prg` como ponto de partida para custo de reposição. Leitura completa
(1424 linhas) mostra que **a rotina não lê nem grava `EC_ERE`, `ECREPOS` ou `ECREPOSUF` como alvo de
gravação** — ela lê `EC_ERE`/`ERECOMP` apenas como fonte auxiliar para calcular alíquotas de PIS/COFINS de
exibição em um relatório (`MedMovelRel()`, `rot_medmovel.prg:381-410`), mas a função de negócio real da
rotina (`MedMovelAjuste()`, `rot_medmovel.prg:1006-1219`) é **importar um arquivo texto de correção de
"média móvel" e sobrescrever `ESTOQ->EMED_ATU`/`EQTE_ATU`/`EVR_ATU`** (custo médio de estoque físico, não
custo de reposição de compra) — grava movimentos de ajuste em `EMOV`/`EMOVIMTO` com `MMOV="IY"/"IX"`
(`rot_medmovel.prg:1105-1136`). Regra de negócio isolada encontrada: **não é permitido zerar a média móvel
de um produto que tem estoque físico positivo** — `IF estoq->eqte_atu > 0 .and. aMedia[nMedia][3] = 0`
gera um erro de importação com o texto **"Erro – Nao permitido zerar Media Movel de Produto com
Estoque"** e pula o registro (`rot_medmovel.prg:1041-1044`).

**Conclusão de escopo**: `rot_medmovel.prg` pertence ao domínio de **custo médio de estoque físico**
(mais próximo de `docs-claude/business-rules/03c-custo-medio-reserva-inventario.md`, fora deste
documento), não ao de custo de reposição de compra. Nenhuma regra deste arquivo deve ser portada como
parte do domínio Custo de Reposição/Rebate.

---

## 3. Rebate de Fornecedor — visão geral dos dois fluxos internos ao motor legado

Dentro do próprio `ECREBATE`/`ECREBPOS` (motor legado, `gan_23f.prg`) existem **dois sub-fluxos**
distintos, acessados por menus separados e usando o campo `BTIP`/contexto diferente:

1. **"Rebate Pré"** (`reb_pre()`, `gan_23f.prg:15280`) — negociação de **redução de preço de compra**
   com o fornecedor, lançada como ficha em `ECREBATE` (cabeçalho único por acordo, chave `BSEQ`), com
   fluxo de aprovação dupla (comercial + financeiro) e geração automática de Nota de Débito contra o
   fornecedor.
2. **"Rebate Pós"** (`reb_pos()`, `gan_23f.prg:19691`) — aplicação do rebate a **um período/produto**
   específico, gravada em `ECREBPOS` (uma posição por produto+período+ficha), com controle de vigência
   (`EDTINI`/`EDTFIM`) e, opcionalmente, limite de quantidade (`EQUANT`/`EQUANT_US`). Inclui um sub-modo
   **"Retroativo"** (`m_reb_pos_retro()`, `gan_23f.prg:16313`) para lançar rebate sobre vendas **já
   realizadas** (não futuras).

Os dois sub-fluxos gravam tabelas diferentes e têm regras de aprovação/cancelamento distintas — tratados
em seções separadas abaixo.

---

## 4. `ECREBATE` — Ficha de Rebate ("Rebate Pré") — ciclo de vida completo

Fonte: `reb_pre()` (`gan_23f.prg:15280-16307`, menu/consulta) e `cust5_1()` (`gan_23f.prg:18685-19690`,
tela de inclusão/alteração da ficha).

### 4.1 Criação (`cust5_1`, inclusão)

- O usuário informa o produto e a UF (ou `"TT"` para todos os estados); o fornecedor (`BCFOR`) é
  **auto-derivado** a partir do último movimento de compra (`MMOV="CM"`) desse produto no CD de São
  Paulo (`_CDSP`), não digitado — `sele emov ... seek str(nfir,1)+_CDSP+cCodPro+"CM" ... cBCFor :=
  mcodfc` (`gan_23f.prg:18869-18881`). Se não há entrada localizada, o campo fica vazio e precisa ser
  preenchido manualmente por busca em `SCADGER` (`gan_23f.prg:18889-18905`).
- Antes de gravar, o sistema varre estoque em todas as filiais (ou só as da UF informada) para propor a
  quantidade referencial (`BQTEFIS`/`BQTETRANS`) usada como base do cálculo (`gan_23f.prg:18950-19392`
  aprox.) — **quantidade física em estoque + em trânsito**, não quantidade comprada/vendida.
- **Alerta de ficha duplicada no mesmo dia**: antes de gravar, o sistema verifica se já existe rebate
  lançado para o mesmo produto na mesma data de emissão (`BDTEMIS = Date()`) e, se existir, avisa
  literalmente: **"Ja existe Rebate lancado com a data de emissao [data]. Se voce repetir os Estados:
  [lista] NAO sera considerado no Custo Reposicao..."** (`gan_23f.prg:18826,18846`) — o usuário pode
  prosseguir mesmo assim (`sn("Continuar para UFs diferentes de: ...")`), mas o aviso deixa claro que
  **fichas duplicadas por UF no mesmo dia não afetam o custo de reposição** (não fica claro no código lido
  qual o mecanismo exato de exclusão — **[INFERÊNCIA]**: provavelmente a query de `rcusto.prg`/`rpreco.prg`
  que lê `ECREBATE` para o cálculo de custo usa uma condição de unicidade por produto+data que descarta
  a segunda ficha).
- **Tipo do rebate (`BTIP`)**, escolhido na tela: `"R"` = rebate de **preço** (Pre'), unidade base fixada
  a partir de agora (`BUNITBASE`, `BDTBASE`); `"M"` = rebate de **margem** (Pós), com período
  `BDTBASE..BDTPOS` (`gan_23f.prg:19410-19442`). Fórmula do valor unitário base, distinta por tipo:
  ```
  if cTip=="M"
     nUnitBase := mat->mvprep - round(v3/nQtde,2) + (round(v3/nQtde,2)*vreversao)
  else
     nUnitBase += (round(v3/nQtde,2)*vreversao)
  endif
  ```
  (`gan_23f.prg:19438-19442`) — `vreversao` é um fator de correção financeira proporcional aos dias entre
  a emissão e a primeira data de aplicação prevista (`(dtAplicacao1 - dDtEmis) * (taxa_fin/30) / 100`,
  `gan_23f.prg:19397`). Para `BTIP="M"`, o valor base é a **diferença entre o custo de reposição atual do
  produto (`MAT->MVPREP`) e o valor unitário negociado do rebate**, ajustada pela reversão financeira —
  ou seja, o "ganho" é medido relativo ao custo corrente, não a um valor fixo.
- Quando `BTIP="M"` e a variável de contexto `lKey_Rebate` está ativa, o usuário ainda escolhe entre
  **"Pos DEFINIDO"** (`BTIPO_POS="D"`, gera Nota de Débito assim que aprovado) e **"Pos A DEFINIR"**
  (`BTIPO_POS="A"`, geração de ND adiada até o fim do período) (`gan_23f.prg:19415-19432`).
- Se `nUnitBase==0` na inclusão, a ficha é **descartada silenciosamente** com o aviso "Ficha cancelada..."
  em vez de ser gravada (`gan_23f.prg:19469-19470`).
- O número de sequência (`BSEQ`) é obtido varrendo `MAX(bseq)+1` de toda a tabela **no momento da
  gravação** (`gan_23f.prg:19488-19506`) — não há sequence/identity dedicado; sob concorrência alta isso
  é uma fonte potencial de colisão de chave (mitigada apenas pelo fato de ser uma tela manual de baixo
  volume) — **[INFERÊNCIA sobre risco]**, não há lock explícito de tabela durante essa leitura.
- Quando a UF é `"TT"` (todos os estados) ou o rebate cobre várias UFs com estoque, uma linha por UF é
  gravada em `ECREBATEUF` (`BSEQ` + `UUF` + quantidades por estado) — tabela auxiliar não coberta pela
  Fase 1 mas usada em conjunto (`gan_23f.prg:19580-19629`).

### 4.2 Aprovação — dupla alçada nominal, mas **uma única ação de usuário libera as duas**

O fluxo de aprovação (opção `"A"` na tela `reb_pre`) exige que o usuário tenha a permissão
`myat(sen_nome,_gnegocio2)>0` (grupo de negócio) ou seja `master`, e **reautentica a senha via
`SessionSecurity`** antes de aprovar (`gan_23f.prg:15705-15726`). Porém, a ação de aprovação grava **os
dois carimbos de aprovação na mesma transação**:

```
repl bap_c with sen_nome, bapdt_c with date()   // Comercial
repl bap_f with sen_nome, bapdt_f with date()   // Financeira
```
(`gan_23f.prg:15731-15732`). **Não há dois usuários distintos aprovando em momentos distintos no fluxo
principal lido** — o mesmo usuário, com uma única senha, preenche as duas colunas de aprovação
("Comercial" e "Financeira") no mesmo clique. Há um bloco logo abaixo que preenche `bap_f` isoladamente
se só `bap_c` estivesse vazio (`gan_23f.prg:15748-15761`), sugerindo que o desenho original previa
aprovações em dois momentos, mas o caminho realmente executado no código lido sempre grava ambas de uma
vez. **Candidato a gap de segregação de funções** — ver seção de validação humana.
Reaprovação é bloqueada: **"Ja' tenho aprovacao, nao pode reaprovar..."** se ambas já preenchidas
(`gan_23f.prg:15709`); se a ficha já foi reprovada por alguém, a aprovação é recusada com **"Este rebate
foi reprovado pelo usuario [nome]"** (`gan_23f.prg:15707`).

### 4.3 Geração automática da Nota de Débito na aprovação

Imediatamente após a dupla aprovação ser confirmada, **se** `lKey_Rebate` estiver ativo **e** (`BTIP="M"`
com `BTIPO_POS="D"` **ou** `BTIP="R"`), o sistema gera a Nota de Débito **sem intervenção humana
adicional** (`gan_23f.prg:15929-16037`):

- Valor da ND = `BVBUNRE * BQTE` (valor unitário bruto × quantidade referencial) (`gan_23f.prg:15933`).
- Condição de pagamento (`JCPG`) é derivada de `BFORM`: `"D"`(Depósito)→`"01"`, `"A"`(Aplicável na
  duplicata)→`"02"`, `"P"`(Produto no pedido)→`"04"`, `"N"`(NF Serviço)→`"05"`, senão `"03"`
  (`gan_23f.prg:15941-15951`).
- **Se o fornecedor tem "acordo comercial" cadastrado** (`pesq_forn_acordo(cFornec)`), a ND usa tipo
  `"MD"` e vencimento de **60 dias**, e a descrição fixa vira **"ACORDO COMERCIAL"** (ocultando o motivo
  original do rebate); sem acordo, tipo `"VO"` e vencimento de **30 dias**, com o motivo real preenchido
  a partir de `BMOTIV1/2/3` (`gan_23f.prg:15971-16009`).
- O número da ND é obtido de `PegaId("NOTADEBITO","00")` (gerador de sequência dedicado — **não** mais
  incrementando `SPARAMTO->PNUM_ND` manualmente; o código antigo que fazia isso está comentado com uma
  nota indicando substituição, `gan_23f.prg:15984-15990`).
- A ND é gravada em `JNDEB` (cabeçalho) + `JNDEBCP` (detalhe, 1 item) com `JREBATE := ECREBATE->BSEQ`
  (rastreabilidade) (`gan_23f.prg:15992-16017`), e o número gerado é gravado de volta em
  `ECREBATE->BND` (`gan_23f.prg:16018-16027`).
- Se a condição de pagamento (`JND_CPG->GFLAGSERV=="S"`) indica que a forma exige **Nota Fiscal de
  Serviço**, uma NF de serviço é criada automaticamente via `cria_nfsrv(jndeb->jnumero)`
  (`gan_23f.prg:16029-16031`) — outro efeito colateral automático, sem gate humano adicional.
- Um e-mail de notificação de aprovação (com o número da ND, se gerada) é disparado para a lista de
  usuários do grupo de negócio da linha do produto, tanto por rede interna (`ger_mail`) quanto por
  e-mail externo (`ger_email`) (`gan_23f.prg:16074-16137`).

### 4.4 Reprovação, Exclusão e Alteração

- **Reprovar** (opção `"R"`) exige permissão específica via régua `_REBATEPRE_REPROVAR`
  (`myat(sen_nome,_desenv+regua("_REBATEPRE_REPROVAR"))>0`), só é permitida se a ficha **ainda não tem**
  as duas aprovações, e **exige motivo obrigatório** (`!empty(bmotiv1)`) (`gan_23f.prg:16141-16162`).
  Dispara e-mail de notificação de reprovação (mesmo padrão da aprovação).
- **Excluir** (opção `"E"`) só é permitida se a ficha **não** tem nenhuma aprovação **e já foi
  reprovada** — regra em cascata: `!empty(bap_f) .or. !empty(bap_c)` → **"Nao posso excluir rebate
  APROVADO !"**; `empty(breprov)` → **"Nao posso excluir rebate sem a sua REPROVACAO pela Dir.Coml. !"**
  (`gan_23f.prg:16265-16268`). Ou seja: o único caminho para apagar uma ficha de rebate pré é primeiro
  reprová-la formalmente.
- **Alterar** (opção `"T"`, delega para `cust5_1(.t.)`) só é permitida se a ficha ainda não tem nenhuma
  aprovação (`gan_23f.prg:16289-16293`); ao reabrir para alteração, o sistema **limpa `BREPROV`**
  automaticamente (`Replace breprov with " "`, `gan_23f.prg:19478`) — uma ficha previamente reprovada
  volta ao estado "pendente" assim que é editada, sem exigir nova decisão explícita sobre a reprovação
  anterior.
- **Correção de quantidade** (opção `"C"`) é restrita a uma lista hardcoded de logins no código
  (`myat(sen_nome,_desenv+"MARIO_MARIE_JULIO__")>0`, `gan_23f.prg:15633`) — **anti-padrão de
  autorização por nome de usuário fixo no código-fonte**, e só funciona se a ficha já tem as duas
  aprovações (`if empty(bap_c) .or. empty(bap_f) then myalert("Somente podera'alterar apos
  aprovacoes...")`, `gan_23f.prg:15634-15637`). Ao corrigir a quantidade, o sistema também ajusta/gera
  o título `TCTP` tipo `"BB"` correspondente (ver seção 6).

---

## 5. `ECREBPOS` — Posição de Rebate ("Rebate Pós") — ciclo de vida completo

Fonte: `reb_pos()` (`gan_23f.prg:19691-20811` aprox.).

### 5.1 Status derivado (`ret_stsreb`, `ganlib2.prg:32362-32409`)

O status exibido para cada posição **não é um campo persistido** — é calculado on-the-fly a partir de
outros campos, nesta ordem de prioridade:

```
1. "A" (Aberto)      : edtfim >= hoje  E (sem limite OU equant_us < equant)  E sem interrupção (eusr_int vazio)
2. "N" (N.D.Emitida) : ENOTADEB preenchido        <- avaliado ANTES de "Cancelado"!
3. "C" (Cancelado)   : EUSR_CANC preenchido
4. "F" (Finalizado)  : edtfim < hoje OU (com limite E equant_us >= equant) OU interrompido (eusr_int preenchido)
5. "R" (Retroativo)  : ECODRETR > 0
6. "T" (indefinido/fallback)
```
(`ganlib2.prg:32385-32397`). **Ponto de atenção**: como a checagem de `"N"` (nota de débito emitida)
acontece **antes** da checagem de `"C"` (cancelado), uma posição que teve ND emitida e **depois** foi
cancelada continuará sendo exibida como status `"N"`, nunca `"C"`, na tela de consulta — **possível
inconsistência de UX/relatório a validar com o time de negócio** (ver seção final).

### 5.2 Inclusão / Alteração (`cOper="I"`/`"A"`)

- Na inclusão, o sistema alerta que **"A O.Compra Indicada nao podera' estar atendida..."** quando a
  forma de aplicação é produto no pedido — mas essa mensagem pertence ao fluxo de `ECREBATE`
  (`gan_23f.prg:19399-19401`), reaproveitado no de `ECREBPOS`.
- Antes de confirmar uma nova posição, se já existir outra posição vigente (`Finalizada ou Aberta`) para
  o mesmo produto no mesmo período, o sistema pergunta explicitamente **"Existem Rebates Pos
  (Finalizados ou Abertos) no mesmo periodo informado acima. Confirma novo rebate ?"**
  (`gan_23f.prg:20303`) — **não bloqueia sobreposição de período**, apenas avisa; múltiplas posições
  sobrepostas para o mesmo produto são permitidas se o usuário confirmar.
- **Confirma-se a regra já suspeitada na Fase 1**: `EQUANT` só recebe o valor digitado quando o operador
  marca "flag limite" (`EFLAGLIM`); caso contrário é forçado a zero — `equant with
  if(c_flaglim=="S",n_quant,0)` (`gan_23f.prg:20466`) — ou seja, **`EQUANT=0` é a codificação
  explícita de "sem limite de quantidade"**, não um valor "não informado".
- O valor unitário bruto do rebate (`EVBUNRE`) e a alíquota combinada de PIS/COFINS (`EPISCOF`) usam as
  mesmas funções auxiliares de `ECREBATE`: `dgCalcReb()`/`dgVbUnRe()` (`gan_23f.prg:73094-73112`), que
  simplesmente aplicam `EVRUNIT := EVBUNRE * (1 - EPISCOF/100)` — ou seja, o valor "líquido" do rebate é
  sempre o bruto informado deflacionado pelo PIS/COFINS combinado, nunca calculado por alíquotas
  separadas de PIS e de COFINS.
- Associação a **tabelas de preço específicas** (`ECREBTAB`, uma linha por `TFICHAREB+TTABELA`) permite
  restringir a posição de rebate a um subconjunto de tabelas de venda (`"TT"` = todas)
  (`gan_23f.prg:20377-20462`) — usado depois por `f_vlrreb()` (seção 5.5) para filtrar quais tabelas de
  preço recebem o desconto.

### 5.3 Interromper (`cOper="R"`) vs. Cancelar (`cOper="C"`) vs. Excluir (`cOper="E"`) — três operações distintas com efeitos diferentes

Estas três operações são frequentemente confundidas em outros sistemas, mas no GAN têm semânticas
claramente distintas:

| Operação | Campo gravado | Efeito | Reversível? | Efeito contábil |
|---|---|---|---|---|
| **Interromper** (`"R"`) | `EUSR_INT`/`EDT_INT`/`EHORA_INT`/`EMOT_INT` | Empurra o status para `"F"` (Finalizado) — a posição para de valer a partir de agora, mas **o registro permanece** | Não há operação de "reabrir" encontrada | Nenhum lançamento contábil disparado no código lido |
| **Cancelar** (`"C"`) | `EUSR_CANC`/`EDT_CANC`/`EHORA_CANC`/`EMOT_CANC` | Status vira `"C"` — **o registro permanece**, mas `contabiliza("C", ficha)` é chamado | Não | **Sim** — gera lançamento de despesa para os valores já provisionados |
| **Excluir** (`"E"`, via `ExRebPosFut`) | idem cancelar, **e então `DbDelete()` físico** | Registro é **fisicamente apagado** de `ECREBPOS` | N/A (perdido) | Nenhum (não passa por `contabiliza`) |

Ambas "Interromper" e "Cancelar" pedem confirmação e motivo obrigatório antes de prosseguir
(`gan_23f.prg:20502-20515,20539-20560`); "Cancelar" tem um alerta prévio mais grave, citado literalmente:
**"Ao cancelar o Rebate, todos os valores que ja foram provisionados serao contabilizados como despesas e
afetarao diretamente o resultado. Confirma Cancelamento ??"** (`gan_23f.prg:20539-20542`), seguido de uma
segunda confirmação **"Deseja realmente efetuar o cancelamento ?"** (`gan_23f.prg:20547`) — dupla
confirmação, only-once-not-reversible.

**Excluir (`ExRebPosFut`, `gan_23f.prg:20776-20810`)** é a operação mais restritiva:
"Excluir/Interromper Rebate Pos Com Vigência Futura" (comentário do autor, WDB CR3618) — **só o usuário
que criou a posição (`EUSR_INCL`) ou um usuário `master` pode excluir**; qualquer outro recebe:
**"Essa ficha so podera ser excluida por [usuario] ou por usuario MASTER."**
(`gan_23f.prg:20780-20781`). Antes do `DbDelete()` físico, o sistema **grava um log de auditoria** em
arquivo texto separado (`LOGTXT(...,"rebateposexcluidos")`, `gan_23f.prg:20792-20795`) — motivo fixo:
**"EXCLUSAO DE REBATE NAO VIGENTE"** (`gan_23f.prg:20784`) — preservando rastreabilidade mesmo com a
exclusão física do registro principal.

### 5.4 Emissão manual de Nota de Débito (`cOper="N"`, `GeraNotaDeb`, `gan_23f.prg:20816-20990`)

Independente da geração automática de ND no fluxo de `ECREBATE` (seção 4.3), existe um caminho **manual**
para emitir ND a partir de uma posição `ECREBPOS` já aberta: opção `"N"` na tela `reb_pos`. Regras:

- Valor calculado como `EVBUNRE * EQUANT_US` (valor unitário bruto × **quantidade já usada**, não a
  quantidade limite) (`gan_23f.prg:20587`). Se o resultado é zero, a operação é bloqueada com
  **"Este rebate nao gerou valores para serem cobrados do fornecedor !"** (`gan_23f.prg:20590`).
- Chama `GeraNotaDeb()`, que abre uma tela para o usuário informar condição de pagamento e até 5 linhas
  de observação (`gan_23f.prg:20876-20899`) — a menos que o fornecedor tenha "acordo comercial"
  (`pesq_forn_acordo`), caso em que a condição é fixada em `"02"` e a observação fixa vira **"ACORDO
  COMERCIAL"**, sem input do usuário (`gan_23f.prg:20883-20887`), mesmo padrão de ofuscação de motivo
  visto na seção 4.3.
- Se a operação falha (não localizou `JND_CPG`, `SPARAMTO` ou `MAT`), alerta **"ATENCAO ! Nao foi
  possivel gerar a Nota de Debito."** (`gan_23f.prg:20598`); em caso de sucesso, informa **"Foi gerada a
  nota de debito Nr. : [numero]"** (`gan_23f.prg:20610`) e grava o número em `ECREBPOS->ENOTADEB`.
- **Não há validação que impeça gerar a ND mais de uma vez** para a mesma posição no código lido — uma
  segunda chamada a `"N"` sobrescreveria `ENOTADEB` com um novo número (a ND anterior ficaria "órfã" em
  `JNDEB`, sem vínculo remanescente) — **[INFERÊNCIA de risco]**, não há checagem `if !empty(enotadeb)`
  antes de permitir a opção.

### 5.5 `EQUANT_US` — achado crítico: contador de uso **não é incrementado** no fluxo prospectivo

A Fase 1 já suspeitava que `EQUANT==0` significa "sem limite" (agora confirmado, seção 5.2). Investigamos
adicionalmente **onde `EQUANT_US` é incrementado** ao longo da vida de uma posição — e o resultado é
significativo:

- Buscando em todo o código-fonte (`gan_23f.prg`, `ganlib1.prg`, `ganlib2.prg`, `ganlib5.prg`,
  `pr_ped.prg`, `cpmail.prg`) por qualquer atribuição incremental a `EQUANT_US` (`equant_us = equant_us +
  ...`, `equant_us += ...`, `UPDATE ... SET equant_us = equant_us + ?`), **nenhuma ocorrência foi
  encontrada**.
- As únicas gravações de `EQUANT_US` são: (a) na tela `reb_pos`, onde o campo é **apenas exibido**
  (`@08,64 SAY n_quant_us`, nunca `GET` — `gan_23f.prg:20191`) e regravado com o **mesmo valor** que já
  tinha (`gan_23f.prg:20467,20480`), portanto um no-op; e (b) no processo em lote de posições
  **retroativas** (`ganlib5.prg:53859`, ver seção 5.6), onde `EQUANT_US` é fixado igual a `EQUANT` **no
  momento da criação** — ou seja, a posição já nasce "100% usada".
- **Conclusão**: para posições de rebate lançadas prospectivamente (para consumo futuro em compras —
  fluxo `cOper="I"` de `reb_pos`), `EQUANT_US` fica **congelado em zero indefinidamente**, a menos que
  algo fora deste código-fonte a atualize. A leitura de `EQUANT_US` que efetivamente influencia decisões
  de negócio (`pr_ped.prg:2286,2297`, função `f_vlrreb()`) é **somente leitura** — ela usa
  `equant_us < equant` para filtrar quais posições ainda têm saldo e somar seus `EVRUNIT` ao valor de
  rebate que **deflaciona o preço mínimo de compra aceitável** (`liberapr()`, `pr_ped.prg:2237-2255`),
  mas **nunca grava de volta** o quanto foi efetivamente consumido.
- A Fase 1 já registrava a suspeita (não confirmada) de que o consumo seria feito em `fcarped.prg`
  ("conferência de pedido de compra") — **esse arquivo não existe no diretório-fonte disponibilizado**
  (`fcarped.prg` não encontrado em `gan2/`), portanto **não foi possível confirmar nem refutar** se existe
  algum outro ponto do sistema (não presente neste checkout) que incrementa `EQUANT_US`. **Este é um
  ponto que precisa de validação humana antes da reescrita** — se de fato não existe consumo incremental
  em lugar nenhum do sistema, o controle de limite de quantidade de `ECREBPOS` é, na prática,
  **inoperante** para posições lançadas manualmente (o limite é checado contra `EQUANT_US=0` para sempre,
  então nunca "estoura").

### 5.6 Rebate Pós Retroativo — posições que já nascem 100% consumidas

O sub-modo retroativo (`m_reb_pos_retro()`/`reb_pos_retro()`, `gan_23f.prg:16313+`, e o processamento em
lote em `ganlib5.prg:53780-53920`) segue uma lógica **fundamentalmente diferente** do fluxo prospectivo:
ele **primeiro identifica vendas já realizadas** no período informado (via uma tabela de staging
`TMP_REBATE`, populada a partir de `frsaid`/`frscomp` — notas de venda já emitidas), soma a quantidade
vendida por produto (`TMP_REBATE->QUANT_AC`), e **só então** cria a posição em `ECREBPOS` já com:

```
ECREBPOS->EQUANT    := TMP_REBATE->QUANT_AC   // quantidade que JÁ foi vendida no período
ECREBPOS->EQUANT_US := ECREBPOS->EQUANT       // marcada como 100% usada, na criação
ECREBPOS->EVRUNIT   := Round(TMP_REBATE->VL_REB, 2)
```
(`ganlib5.prg:53850-53868`). Ou seja: para rebate retroativo, `EQUANT`/`EQUANT_US` não representam um
limite futuro a ser consumido — representam um **registro histórico já fechado** do que foi vendido e
rebatido. Cada posição retroativa é vinculada a uma "ficha de retroativo" (`ECREBRETR->RCODRETR`,
tabela auxiliar não coberta pela Fase 1) via `ECREBPOS->ECODRETR` (`ganlib5.prg:53868`), e paralelamente
o sistema grava uma linha em `EMOVREB` por venda/devolução (`mtipo="S"`/`"E"`) associada, usada
posteriormente pela função de auditoria `rebposcomp()` (seção 6) para reconstituir o extrato de
movimentações que geraram aquela posição.

O código também demonstra que o rebate retroativo, quando processado por linha de produto (não pelo
lote `TMP_REBATE`), grava diretamente em uma tabela adicional de log analítico **`VMBASE_LOG`** (nome
inferido do contexto, "Lançamento de Rebate Pós retroativo") com granularidade de conta contábil, valor
bruto e líquido por SKU/NF (`ganlib5.prg:53780-53817`) — infraestrutura de auditoria fiscal/contábil que
não existe no fluxo prospectivo.

---

## 6. As 4 formas de aplicação do rebate (`BFORM`) — fluxo e destino final

O campo `BFORM` (`ECREBATE`) determina como o valor do rebate é efetivamente recebido/compensado.
Confirmado em `reb_pre()` (`gan_23f.prg:15768-15923`, bloco de pós-aprovação):

| `BFORM` | Significado | O que acontece na aprovação |
|---|---|---|
| `"D"` | Depósito Bancário | Cria um título `TCTP` tipo `TPDTIP="BB"`, `TPDNUM` = data no formato `AAMMDD`, valor **negativo** (`v3*-1`, é um crédito a receber, não a pagar), com `TPDOCBC := "BB:"+strzero(bseq,6)` (chave de conciliação) e vencimento **fixo em `date()+30`** (`gan_23f.prg:15768-1783`). Contrapartida contábil lançada em `SPRELAN` usando débito/crédito de `ECADMOV->(seek "BB")`. |
| `"A"` | Aplicável na duplicata | Se `BAPL1==0` (nenhuma parcela específica indicada), cria um único título `"BB"` igual ao caso Depósito (`gan_23f.prg:15784-15798`). Se há parcelas específicas (`BAPL1..BAPL6`), o sistema **copia a estrutura da tabela `tctp`**, localiza os títulos originais correspondentes a cada `BAPLn` do fornecedor, distribui o valor do rebate proporcionalmente entre eles (`v := round(v3/lastrec(),2)*-1`, com ajuste de arredondamento no último) e recria os títulos com o valor abatido (`gan_23f.prg:15799-15922`) — isto é, o rebate **reduz diretamente o valor a pagar em duplicatas específicas do fornecedor**, não gera um novo título isolado. |
| `"P"` | Produto no pedido | Sem lançamento financeiro automático encontrado no bloco de aprovação — a Nota de Débito ainda é gerada (seção 4.3) com `JCPG="04"`, mas a "aplicação" em si (abater produto de um pedido específico) não está no trecho lido de `reb_pre`; a referência ao pedido fica em `BAPL1` (número do pedido, `jcadoc->ocdt+30`, seção de vencimento em `cust5_1`, `gan_23f.prg:19402-19408`). **[INFERÊNCIA]**: o abatimento em si provavelmente ocorre no módulo de recebimento/conferência de pedido, fora do código lido. |
| `"N"` | NF de Serviço | Gera a Nota de Débito normalmente e, se `JND_CPG->GFLAGSERV=="S"`, **adicionalmente** cria uma Nota Fiscal de Serviço via `cria_nfsrv(jndeb->jnumero)` (`gan_23f.prg:16029-16031`) — a NF de serviço documenta fiscalmente a prestação que justifica o rebate (comum em acordos de verba de marketing/trade). |

Em todos os casos, o destino final comum é a **Nota de Débito** (`JNDEB`/`JNDEBCP`) contra o fornecedor —
`BFORM` decide apenas **como o valor é liquidado financeiramente** (depósito bancário vs. abatimento em
título existente vs. sem lançamento automático vs. com NF de serviço adicional), não se há ou não Nota de
Débito.

---

## 7. Conciliação de recebimento — `cpmail.prg` (Etapa 02/19 do job noturno)

`cpmail.prg` é um job em lote de 19 etapas ("Gerador automatico de net-mails", `cpmail.prg:6`) cuja
segunda etapa (**"Etapa 02/19 - Revisando Rebate..."**, `cpmail.prg:168`) reconcilia quanto de cada ficha
de `ECREBATE` foi efetivamente **recebido/pago**, cruzando com os títulos `TCTP` tipo `"BB"`:

- Primeiro normaliza o campo `TPDOCBC` de todos os títulos `"BB"` para o formato canônico
  `"BB:"+strzero(bseq,6)`, cobrindo variações históricas de formatação (`TPDOCBC` nulo mas com `"BB:"` no
  campo de observação; prefixo `"B0"` antigo; campos com mais de 9 caracteres) — via `UPDATE ... CASE
  WHEN ...` em SQL (`cpmail.prg:172-181`) ou laço registro-a-registro no modo DBF legado
  (`cpmail.prg:196-213`).
- Para cada ficha com `BSTATUS` (pago) ainda falso, soma `ABS(TPJUR - TPCDESC - TPVALPG)` de todos os
  títulos `"BB"` daquele `BSEQ` como valor efetivamente recebido (`vx`, `cpmail.prg:266-274`), e grava:
  ```
  repl bvrtot with round(((bqte*bunit)/(1+(bipi/100)))*(1-(bicm/100)),2),
       bvrrec with if(abs(vx)>bvrtot, bvrtot, abs(vx)),
       bstatus with abs(bvrtot-bvrrec)<2      // tolerância de R$ 2,00
  ```
  (`cpmail.prg:277-278`) — **mesma tolerância de R$ 2,00 usada em `reb_pre()`** (seção 4, consistente
  entre os dois pontos do sistema).
- Um segundo laço tenta casar por **valor e observação** (`at(strzero(bseq,6),tobs)>0` e
  `bvrtot<=tpvalpg`) os casos em que `BVRREC` ainda ficou zerado após o primeiro laço
  (`cpmail.prg:328-353`) — uma heurística de fallback para reconciliar títulos cujo `TPDOCBC` não foi
  normalizado corretamente.
- Comentário do próprio autor confirma a natureza "fila de processamento" de `ECREBATE` já registrada na
  Fase 1: **"essa tabela ja e temporaria"** (`cpmail.prg:326`) — reforça que, apesar de persistida em
  Oracle, a tabela é conceitualmente tratada como uma fila que é relida e reprocessada a cada execução do
  job, não como um cadastro estático.

---

## 8. `rebposcomp()` — extrato de movimentações de uma posição (auditoria)

`rebposcomp(nFicha)` (`gan_23f.prg:20996-21127` aprox.) monta um relatório de auditoria lendo `EMOVREB`
filtrado por `MFICHAREB`, classificando cada linha por tipo de movimento a partir de `MTIPO`/`MCANC`:

| `MTIPO` | `MCANC` | Classificação exibida | Efeito no total (quantidade e valor) |
|---|---|---|---|
| `"E"` (entrada/devolução) | `"N"` | `DEVOLUCAO` | Subtrai do total |
| `"E"` | `"S"` (cancelado) | `CANC.DEV.` | Soma de volta ao total |
| `"S"` (saída/venda) | `"N"` | `VENDA` | Soma ao total |
| `"S"` | `"S"` (cancelado) | `CANC.VENDA` | Subtrai do total |

(`gan_23f.prg:21037-21052`). Para movimentos do tipo `"E"`, o número do documento exibido é resolvido
substituindo `MDOCTO` (remito interno) pelo número da nota fiscal externa correspondente via `ERENT->
TDOCEXT` (`gan_23f.prg:21029-21031`) — trazendo o documento no formato que o usuário reconhece (número
da NF), não o identificador interno.

**Observação de arquitetura**: como confirmado na seção 5.6, `EMOVREB` só é alimentada pelo fluxo
**retroativo** (`gan_23f.prg:16837,16902` e `ganlib5.prg:53919`) — logo `rebposcomp()`, embora acessível
a partir da tela `reb_pos` para qualquer ficha, só retornará linhas úteis para posições criadas pelo
fluxo retroativo; para posições prospectivas normais, o extrato virá vazio.

---

## 9. O motor "novo" de rebate na venda (`valor_rebate`/`RB_FICHA_REBATE*`) — por que `ECREBATE`/`ECREBPOS` não bastam

Achado central deste documento (ver introdução). Rastreado a partir de `gera_reb()` (`ganlib2.prg:32419`,
chamada sempre que uma NF de saída/venda ou devolução é emitida ou cancelada — `stipdoc $
"VF_VM_RU_N1_W3_MF"` para saída, `ttipdoc $ "DV_DF_RR_N2_W4_MD_R2_R3"` para devolução), que delega item a
item para `valor_rebate()` (`ganlib5.prg:443`):

- Para `cTipo="S"` (venda), a consulta principal (`ganlib5.prg:562-599`) busca em
  `RB_FICHA_REBATE` `INNER JOIN RB_CONTA`, `RB_FICHA_REBATE_ITEM`, `RB_FICHA_REBATE_UF`,
  `RB_FICHA_REBATE_TABELA_APL` — filtrando por SKU, vigência (`DTINICIO`/`DTFIM`, com **tolerância de 5
  dias extras quando `RB_CONTA.TIPO='4'`**, `gan_23f.prg` equiv. `CASE B.TIPO WHEN '4' THEN A.DTFIM+5
  ELSE A.DTFIM`, `ganlib5.prg:590`), tabela de venda e UF — **nenhuma tabela do escopo Fase 1
  (`ECREBATE`/`ECREBPOS`) é lida nesta consulta**.
- Para `cTipo="E"` (devolução/cancelamento), a consulta é sobre `RB_FICHA_REBATE_TABELA_LANC` (lançamento
  já registrado no momento da venda original, localizado por filial+NF+série+SKU) e sua ficha em
  `RB_FICHA_REBATE` (`ganlib5.prg:1021-1044`) — também fora do escopo Fase 1.
- A mesma função `valor_rebate()` é reaproveitada por `retficreb()` (`ganlib2.prg:58872-58897`), que por
  sua vez é chamada tanto por `VlrRebate()` (`ganlib1.prg:68764-68818`, usada em `revetb.prg` — o motor de
  formação de preço de venda documentado em `06c` — para **deflacionar o custo antes de calcular
  markup**) quanto pela função `RetornarVlrRebateItem()` em `gan_23f.prg`. **Achado de código morto**:
  `RetornarVlrRebateItem()` (`gan_23f.prg:61694`) tem **todo o corpo comentado** (bloco `/* ... */` de
  61696 a 61727) — a função só existe como declaração, seu corpo real (que citaria `Retficreb()`) nunca
  executa; qualquer chamador dela hoje recebe `NIL`.
- Regra de exceção global: se a régua `_BLOQ_REBATE` contém `"SIM"`, `valor_rebate()` retorna `0.00`
  incondicionalmente sem consultar nada (`ganlib5.prg:511-514`) — um kill-switch operacional para
  desligar todo o cálculo de rebate de venda de uma vez.
- Regra de tolerância de preço (`RB_CONTA.TIPO="4"`, "Premium Seller" propriamente dito): quando o valor
  unitário vendido (`nVlrUni`, lido de `frscomp->rsunit`) diverge do valor negociado
  (`RB_FICHA_REBATE_UF.VLR_NEGOC`) em mais de **R$ 1,00 para mais ou para menos**, a ficha é **excluída**
  da lista de rebates aplicáveis àquela venda (`ganlib5.prg:644-648`) — o rebate "Premium Seller" só se
  aplica se o preço de venda praticado bateu (com tolerância de R$ 1) com o preço negociado com o
  fornecedor.

**Conclusão prática para a reescrita em Java**: o domínio "rebate de fornecedor" tem, na prática, **dois
subsistemas de produção simultâneos**. Reescrever apenas `ECREBATE`/`ECREBPOS` reproduziria fielmente o
rebate de **compra** (redução de preço/custo negociada com fornecedor, aplicada como desconto no custo de
reposição e como nota de débito), mas **não** reproduziria o rebate calculado e creditado **no momento da
venda ao cliente final** — que hoje vive inteiramente em `RB_FICHA_REBATE*`, fora do modelo de dados desta
Fase 1. Isso precisa ser levantado como um documento de dados/regras à parte antes de qualquer decisão de
arquitetura para o novo sistema.

---

## Mensagens de erro/alerta literais (consolidado)

| Mensagem | Origem | Contexto |
|---|---|---|
| `"RCusto em execucao, processamento abortado"` | `rcusto_ec_ere.prg:21` | `rcusto.xhb` já rodando — replicação de EC_ERE abortada. |
| `"DBF/indice da EC_ERE inexistente, processamento abortado"` | `rcusto_ec_ere.prg:32` | Arquivo DBF de origem não encontrado. |
| `"Erro – Nao permitido zerar Media Movel de Produto com Estoque"` | `rot_medmovel.prg:1042` | Fora do escopo real do domínio (ver seção 2), citada por ter aparecido durante a leitura. |
| `"Ja existe Rebate lancado com a data de emissao [data]. Se voce repetir os Estados: [lista] NAO sera considerado no Custo Reposicao..."` | `gan_23f.prg:18826,18846` | Alerta (não bloqueio) de ficha `ECREBATE` duplicada no mesmo dia/produto. |
| `"Ficha cancelada..."` | `gan_23f.prg:19470` | `nUnitBase==0` na inclusão — ficha descartada sem gravar. |
| `"Ja' tenho aprovacao, nao pode reaprovar..."` | `gan_23f.prg:15709` | Tentativa de reaprovar ficha já com `bap_c`/`bap_f`. |
| `"Este rebate foi reprovado pelo usuario [nome]"` | `gan_23f.prg:15707` | Tentativa de aprovar ficha já reprovada. |
| `"Somente podera'alterar apos aprovacoes..."` | `gan_23f.prg:15635` | Correção de quantidade (`"C"`) exige as duas aprovações já feitas. |
| `"Nao posso excluir rebate APROVADO !"` | `gan_23f.prg:16266` | Exclusão de `ECREBATE` bloqueada se já aprovado. |
| `"Nao posso excluir rebate sem a sua REPROVACAO pela Dir.Coml. !"` | `gan_23f.prg:16268` | Exclusão de `ECREBATE` exige reprovação prévia. |
| `"Nao posso alterar rebate APROVADO !"` | `gan_23f.prg:16290` | Alteração bloqueada se já aprovado. |
| `"Existem Rebates Pos (Finalizados ou Abertos) no mesmo periodo informado acima. Confirma novo rebate ?"` | `gan_23f.prg:20303` | Alerta (não bloqueio) de sobreposição de período em `ECREBPOS`. |
| `"Deseja realmente interromper o rebate [s/n]"` / `"Motivo :"` | `gan_23f.prg:20502,20508` | Confirmação + motivo obrigatório para interromper posição. |
| `"Ao cancelar o Rebate, todos os valores que ja foram provisionados serao contabilizados como despesas e afetarao diretamente o resultado. Confirma Cancelamento ??"` | `gan_23f.prg:20539-20541` | Primeiro alerta do cancelamento de posição. |
| `"Deseja realmente efetuar o cancelamento ?"` | `gan_23f.prg:20547` | Segunda confirmação do cancelamento. |
| `"Essa ficha so podera ser excluida por [usuario] ou por usuario MASTER."` | `gan_23f.prg:20781` | Exclusão física (`ExRebPosFut`) restrita ao criador ou master. |
| `"Este rebate nao gerou valores para serem cobrados do fornecedor !"` | `gan_23f.prg:20590` | Emissão manual de ND com valor calculado zero. |
| `"ATENCAO ! Nao foi possivel gerar a Nota de Debito."` | `gan_23f.prg:20598` | Falha ao gerar ND manual (`GeraNotaDeb`). |
| `"Foi gerada a nota de debito Nr. : [numero]"` | `gan_23f.prg:20610` | Sucesso na emissão manual de ND. |
| `"Voce nao pode incluir Rebates..."` | `gan_23f.prg:16297` | Usuário sem permissão de inclusão em `ECREBATE`. |
| `"A Inclusao ou Alteracao de Rebates Pre esta Bloqueada!"` | `gan_23f.prg:15502` | Régua `_REBATE_PRE_BLQ` ativa. |
| `"A Inclusao de Rebates Pos por esta funcionalidade esta Bloqueada!"` | `gan_23f.prg:19995` | Régua `_REBATE_POS_BLQ` ativa. |

---

## Comentários do autor que revelam dúvida, bug conhecido ou dívida técnica

- `gan_23f.prg:15633`: lista de usuários autorizados a corrigir quantidade de rebate está hardcoded no
  código-fonte (`"MARIO_MARIE_JULIO__"`) em vez de estar em régua/tabela de permissão — mesmo
  anti-padrão já visto em outros módulos deste sistema (autorização por nome de usuário literal).
- `gan_23f.prg:15925-16037` ("Procedimento de Geracao de Nota de Debito"): a aprovação (`"A"`) e a
  geração automática de ND estão **na mesma transação de tela**, sem separação de responsabilidade —
  aprovar sempre implica, condicionalmente, criar título financeiro e (às vezes) NF de serviço, todos
  como efeito colateral de um único clique.
- `ganlib5.prg:590` (`CASE B.TIPO WHEN '4' then A.DTFIM+5`): tolerância de 5 dias de vigência
  hardcoded para contas do tipo "4" (Premium Seller) sem explicação de motivo no comentário — candidato a
  regra de negócio real mas não documentada.
- `gan_23f.prg:61694-61727`: função `RetornarVlrRebateItem()` inteiramente comentada — código morto que
  simula funcionalidade (a assinatura sugere cálculo de rebate para simulação de rateio de kit) mas nunca
  executa.
- `cpmail.prg:326`: comentário `"essa tabela ja e temporaria"` sobre `ECREBATE`, mesma nota já registrada
  na Fase 1 a partir de outro arquivo — confirma que múltiplos desenvolvedores, em momentos diferentes,
  trataram a tabela como fila de processamento e não como cadastro persistente, apesar de fisicamente ser
  uma tabela Oracle comum.

---

## Pontos que exigem validação humana antes de virar código Java

1. **Dupla aprovação de `ECREBATE` é, na prática, aprovação única**: `bap_c` e `bap_f` são gravados na
   mesma ação por um único usuário autenticado (`gan_23f.prg:15731-15732`). Confirmar com o time de
   controles internos se isso é o comportamento desejado (aprovação única com dois carimbos informativos)
   ou se há, em algum outro ponto do sistema não lido, um fluxo real de duas aprovações por pessoas
   distintas que este documento não capturou.
2. **`EQUANT_US` de `ECREBPOS` nunca é incrementado no fluxo prospectivo** (seção 5.5) — o controle de
   limite de quantidade por posição de rebate parece inoperante fora do fluxo retroativo (que já nasce
   com `EQUANT_US=EQUANT`). Como `fcarped.prg` (candidato apontado pela Fase 1 como o local provável do
   consumo) não está disponível neste checkout, é essencial confirmar com o time se esse arquivo existe em
   produção e incrementa `EQUANT_US`, ou se o controle de limite realmente nunca "estoura" hoje.
3. **Ordem de prioridade de status em `ret_stsreb()` esconde cancelamentos pós-ND** (`ganlib2.prg:32387-
   32390`): uma posição cancelada depois de ter Nota de Débito emitida sempre aparece como `"N"`, nunca
   `"C"`, nas telas de consulta. Confirmar se isso é intencional (ND emitida é irreversível
   independente do cancelamento posterior) ou um bug de exibição.
4. **`ECREBATE`/`ECREBPOS` cobre só rebate de compra — o rebate de venda (Premium Seller,
   `RB_FICHA_REBATE*`) é um sistema separado, fora do modelo de dados Fase 1** (seção 9). Antes de
   desenhar o domínio "Rebate" em Java, decidir com o time se as duas famílias de tabelas serão unificadas
   num único modelo novo, ou se permanecerão conceitos de negócio distintos (rebate de compra vs. rebate
   de venda) com ciclos de vida próprios — isso muda inteiramente o escopo de uma eventual Fase 1/Fase 2
   dedicada a `RB_FICHA_REBATE*`.
5. **Geração de Nota de Débito e (às vezes) de NF de Serviço como efeito colateral automático da
   aprovação**, sem segundo gate humano (seção 4.3) — confirmar se esse nível de automação é aceitável no
   sistema novo ou se deve haver uma etapa de revisão financeira antes da emissão fiscal.
6. **Ausência de proteção contra emissão duplicada de Nota de Débito manual** (`cOper="N"`, seção 5.4) —
   confirmar se de fato não há controle em nenhum outro ponto do sistema (não lido) e, se não houver,
   decidir se a reescrita deve introduzir essa trava.
7. **Regra de negócio de "Custo por Filial" (`RUFIL $ Regua("_FILCUSTOREP_EXC")`) é avaliada por registro,
   não globalmente** (seção 1) — ao desenhar a chave primária de `ECREPOSUF`/`ECADREP` no sistema novo,
   validar com o time se a lista de filiais de exceção (`_FILCUSTOREP_EXC`) é estável o suficiente para
   virar configuração declarativa, ou se muda com frequência (o que sugeriria modelar a granularidade
   por-filial como propriedade do produto/linha, não do ambiente).
8. **Tolerância de R$ 2,00 para considerar uma ficha de rebate "paga"** (`bstatus with
   abs(bvrtot-bvrrec)<2`, presente tanto em `reb_pre()` quanto em `cpmail.prg`) — confirmar se esse valor
   continua adequado (não indexado à inflação) antes de portar como constante fixa.
9. **Chave `BSEQ` de `ECREBATE` gerada por `MAX(bseq)+1` sem sequence/lock explícito** (seção 4.1) — avaliar
   risco de colisão sob concorrência e decidir se o sistema novo deve usar uma sequence de banco desde o
   início (comportamento mais seguro por padrão em Java/Oracle).
