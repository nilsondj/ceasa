# Liberação de Crédito no PDV, Ocorrências, Liberação de NF de Entrada e Expiração de Pedido

> Levantamento de regras de negócio (Fase 2) para o domínio de **FLIBCRED** (liberação de crédito),
> **FP_OCORR** (ocorrências de cobrança), **ENTLIB/DETENTLIB** (liberação de NF de entrada para
> pagamento), **EPEND** (fila de expedição/entrega pendente) e a rotina batch `expirar_pedidos.prg`
> (expiração de pedido de compra e de NF de fornecedor). Complementa
> `docs-claude/data-model/08-financeiro-boletos-pagar-ocorrencias.md`, que traz o esquema de dados
> reconstruído por grep; este documento cobre o **comportamento** (leitura do corpo de funções).
>
> Arquivos lidos por inteiro: `expirar_pedidos.prg`, `ss_gan_ctrlx.prg`, `libera_credito.prg`
> (não estava na lista original, mas foi lido por ser o par funcional imprescindível de FLIBCRED —
> ver seção 1), `acc_liberaorm.prg` (já lido no levantamento do módulo Trocas; revisado aqui apenas
> para confirmar que **não** toca a tabela FLIBCRED — ver observação no fim da seção 1).
> `fincentivo.prg` foi inspecionado (7774 linhas) e **não contém nenhuma referência** a FLIBCRED,
> FP_OCORR, ENTLIB ou EPEND — é a rotina de geração de Nota de Débito de incentivo/verba de
> propaganda para patrocinador (já documentada em `08-financeiro-boletos-pagar-ocorrencias.md`,
> seção JNDEB) e está fora do escopo real deste sub-tema; não foi aprofundado.
> Para `ganlib1-6.prg`, apenas os corpos de função localizados via grep por palavras-chave do
> escopo foram lidos (não a íntegra dos arquivos).

---

## 1. Liberação de Crédito (FLIBCRED)

### 1.1 Existem duas rotinas completamente distintas que gravam em FLIBCRED — não uma só

O enunciado deste levantamento presumia que `caixa_lib.prg` seria a rotina "de liberação pontual no
momento da venda". A leitura do código mostra que **não é bem assim**: existem dois mecanismos
independentes, com donos, gatilhos e telas diferentes, que gravam na mesma tabela FLIBCRED:

1. **`libera_credito.prg`** (arquivo dedicado, ponto de entrada de menu — provavelmente opção GAN9
   citada no comentário de `ganlib4.prg:68739`: *"Centralizado relatório para permitir acesso
   somente no GAN9..."*) — é a rotina **completa e genérica** de liberação de crédito por alçada,
   usada tanto pela tela texto quanto pela API do App do Vendedor (`api-credit.prg`). Libera crédito
   de **qualquer** nota de devolução/crédito (TCREC) do cliente, mediante conferência de alçada do
   usuário e senha gerencial. **[INFERÊNCIA]**: é a rotina "oficial"/canônica de liberação de
   crédito, disponível a qualquer momento, não vinculada a um caixa aberto.
2. **`caixa_lib.prg`, função `Gera_TLojMov_Devolucao()`** (linhas ~15524-16780) — grava FLIBCRED
   **apenas em um caso muito específico**: quando, durante o fechamento de um cancelamento/devolução
   de venda no caixa (troca de mercadoria — "TP"), a nota de crédito gerada (TCREC) pertence a um
   pedido que estava marcado como **refaturamento** (`FCREFAT->origem` bate com a chave do TCREC).
   Neste caso, o sistema libera o crédito **automaticamente**, sem checagem de alçada e sem senha
   gerencial — é um efeito colateral automático do fechamento do caixa, não uma ação deliberada de
   "liberar crédito". O comentário no código é explícito: *"RFS29433 - Ajustes perfil de lojas -
   Verificar se o pedido era de refaturamento e se sim, realizar log de liberação da nota e envio de
   net-mail"* (`caixa_lib.prg:16135, 16292, 16734`).

Portanto, respondendo à pergunta do escopo ("é uma liberação pontual no momento da venda?"): **não
exatamente**. `caixa_lib.prg` não libera crédito no momento da venda — libera automaticamente, sem
intervenção humana, apenas quando uma **devolução/cancelamento em caixa** envolve um pedido de
**refaturamento**. A liberação "pontual" de crédito de uma devolução comum é sempre feita
manualmente através de `libera_credito.prg` (tela) ou `api-credit.prg` (App do Vendedor), com
checagem de alçada. Fonte: `caixa_lib.prg:16135-16155, 16292-16312, 16734-16754`;
`libera_credito.prg` inteiro.

O código de `caixa_lib.prg` que grava FLIBCRED está **triplicado** (uma cópia para o caminho Oracle
"SP21" novo, uma para o caminho DBF antigo dentro do mesmo `If`, e uma terceira dentro de um bloco
de tratamento de "Troco de LC" mais adiante na mesma função) — as três cópias são idênticas campo a
campo. **[INFERÊNCIA]**: isso é duplicação de manutenção (copy-paste), não uma regra de negócio
diferente entre os três pontos — ao reimplementar, uma única função `liberarCreditoRefaturamento()`
cobre os três casos.

### 1.2 `libera_credito.prg` — liberação por alçada (rotina "canônica")

Fluxo (`Function Libera_Credito()` → `Libera_Credito_Main()` → `Libera_Credito_Liberar()`):

1. Autenticação obrigatória via `SessionSecurity()` (usuário + senha), mesmo para acessar o menu
   principal (`libera_credito.prg:44`). Verifica-se se o usuário é "MASTER" (`GANSENHA->SNIVEL`
   igual a `"0"` com 1 caractere).
2. Busca do cliente por código, CPF/CNPJ, nome, número de NF ou "Lista de Casamento" (busca em
   `LSTCOBS` — não documentada aqui, fora do escopo).
3. `Popula_Grid_Creditos()` monta a lista de créditos disponíveis do cliente a partir de `TCREC`:
   filtra por `RDOCTIP` pertencente a `_NOTADEVCREDITO + _SERVICOSDEV` OU (`_NFVENDA_CLI` **e**
   `RVAL < 0`), `!RBAIX` (não baixado) e `Empty(RUSERBX)` (não reservado/em uso por outro processo).
   Para cada crédito, chama `RetStatusCred()` (ver 1.4) para exibir status "LIBERADO"/"BAIXADO"/
   "A LIBERAR" (`libera_credito.prg:495-519`).
4. O usuário marca (`Enter`) os créditos a liberar. Ao marcar, `Marca_Credito()` chama
   `VerificaAlcadaCredito()` — se o usuário não tem alçada para a tabela/filial daquele crédito,
   bloqueia com **"Voce nao possui alcada para liberar este credito"** (`libera_credito.prg:435`).
   Se o crédito já está liberado por outro usuário, pergunta explicitamente **"Credito ja foi
   liberado pelo usuario XXX Para uso na filial YYY. Deseja refazer a liberacao ?"** — ou seja, o
   sistema permite **reliberar** um crédito já liberado, sobrescrevendo o registro anterior
   (`libera_credito.prg:420-424`, e efetivamente em `LiberarCredito()`, que faz
   `DBDelete()`+`DbAppend()` — linhas 793-799 e 827-833 — quando já existe FLIBCRED para a mesma
   chave).
5. **Alçada** (`TrazAlcadaCredito()`, `libera_credito.prg:608-764`): determina quais tabelas
   (`aTabelasAlcada`) e filiais (`aFiliaisAlcada`) o usuário pode liberar, combinando três fontes:
   - Se `MASTER` ou (gerente de loja E não é gerente regional) → acesso total (`"TT"`/`"TT"`).
   - Tabela `SGANGER` (gerente por tabela): gerente de tabela `"92"` (E-commerce) ganha acesso a
     **todas** as filiais; gerente de tabela `"74"` (Corporativo) só pode liberar para uso na
     **filial matriz** (`"00"`); demais gerentes só liberam para as filiais das próprias tabelas.
     Toda tabela cadastrada em `SGANGER` também concede automaticamente acesso à tabela `"LC"`
     (linha 649-651 e 690-692) — **[INFERÊNCIA]**: crédito de Loja de Conveniência/site sempre
     acompanha a alçada de qualquer tabela física.
   - Régua `_ALCADA_CREDITO`, formato documentado no próprio código: `LOGIN-TABELA-FILIAL`
     (ex.: `URBINATI-91-01` ou `URBINATI-TT-TT` para acesso total) — permite conceder alçada
     pontual a um usuário específico sem passar por `SGANGER` (`libera_credito.prg:724-758`).
6. Antes de liberar, exige reautenticação com senha gerencial (`GetAuthentication`,
   `libera_credito.prg:283-286`) e confirmação explícita **"Confirma Liberacao dos Creditos ?"**.
7. Caso especial **VTEX/Gift Card**: se a régua `_VTEX_LIBERA_CREDITO` contém `"SIM"` e o usuário
   está listado em `_USU_CRED_VTEX`, o sistema pergunta se deseja gerar voucher VTEX para os
   créditos marcados; se sim, `FILLIB` é gravado como `"TT"` (valor especial que `RetStatusCred`
   trata como "VTEX" ao invés de nome de filial — `ganlib3.prg:48846-48847`) e o crédito é
   convertido em Gift Card via `GerouGitCardVTEX()` → API Jitter (`addCreditToGiftCard`/
   `createGiftCard`), com registro em tabela `creditos_vtex` (`libera_credito.prg:862-982`). Se a
   geração de 1 ou mais vouchers falhar, os créditos falhados **não são liberados** e o usuário é
   avisado: **"Houve falha na geracao de 1 ou mais vouchers na VTEX, os registros ainda marcados nao
   tiveram seu credito liberado!"** (`libera_credito.prg:328-329`).
8. `LiberarCredito()` (`libera_credito.prg:770-859`) é a gravação efetiva: `DELETE` do FLIBCRED
   existente (se houver, permitindo reliberar) + `DbAppend()` com todos os campos documentados em
   `08-financeiro-boletos-pagar-ocorrencias.md` (EMP, FILIAL, DOCNUM, SERIE, DOCTIP, CODCLI, TABELA,
   USRLIB, DTLIB, HRLIB, FILLIB, VALOR, USRLINUX), seguido de `Gera_Net_Mail_Liberacao_credito()`.

### 1.3 `api-credit.prg` — mesma alçada, via API (App do Vendedor)

`releaseCredit()` (`api-credit.prg:353-514`) é o endpoint JSON usado pelo aplicativo do vendedor.
Reaproveita **as mesmas funções** de `libera_credito.prg`: `VerificaAlcadaCredito()` e
`LiberarCredito()` (linhas 483-484) — ou seja, a regra de alçada é idêntica entre tela texto e API;
não há um caminho "mais permissivo" pelo app. Diferença: a API não pede senha gerencial interativa
(a autenticação é resolvida antes, pelo próprio app/token) e não tem o fluxo de Gift Card VTEX
(chama `LiberarCredito` diretamente, sem o desvio de `cFilialLiberacao := "TT"`). Se o usuário não
tem alçada, a API retorna erro **"Login &lt;usuario&gt; sem alcada para liberacao na filial &lt;filial&gt;"**
e interrompe o processamento de todo o lote de notas enviado (`Break`, `api-credit.prg:487-488`) —
comportamento "tudo ou nada" diferente da tela texto, que permite liberar parcialmente os créditos
marcados e pular os sem alçada.

`api-credit.prg` também expõe `getCredits` (consulta), `validateCartCredits` (valida créditos usados
como forma de pagamento em um carrinho), `creditReservation` e `consultaReservaDV`. Estas duas
últimas implementam um mecanismo de **reserva de crédito para o site**, que é **conceitualmente
diferente de FLIBCRED**: gravam `TCREC->RUSERBX := "site"` e uma linha na tabela **`BIL_CREDIT_DV`**
(inserção/remoção por pedido de site), sem tocar em FLIBCRED (`api-credit.prg:780-906`). Isto é, o
site pode "travar" um crédito para uso num pedido em andamento (reserva) sem que isso constitua
liberação (que continua exigindo alçada e `LiberarCredito()`). **[INFERÊNCIA]**: `BIL_CREDIT_DV` é
tabela de controle do e-commerce, fora do escopo de tabelas solicitado; citada apenas para não
confundir com FLIBCRED numa reimplementação.

### 1.4 Consulta de status do crédito — `RetStatusCred()` (`ganlib3.prg:48807-48929`)

Função central usada tanto por `libera_credito.prg` quanto por telas de consulta. Dado uma chave de
TCREC (Empresa+Filial+NF+Série), retorna uma de três strings fixas:
- **`"A LIBERAR"`** — existe TCREC de crédito válido, não baixado, mas **não há** registro em
  FLIBCRED para aquela chave.
- **`"LIBERADO"`** — existe FLIBCRED para a chave e o TCREC ainda não foi baixado (`!TCREC->RBAIX`).
- **`"BAIXADO"`** — o TCREC já foi baixado (`TCREC->RBAIX == .T.`); neste caso a função ainda
  retorna os dados de quem liberou (se houver FLIBCRED), mas o status prevalece como "BAIXADO".

Regra de elegibilidade do TCREC para ser tratado como "crédito" (repetida em pelo menos 4 lugares do
código — `RetStatusCred`, `VerificaAlcadaCredito`, `Popula_Grid_Creditos`, `LiberarCredito`):
`RDOCTIP` pertence à régua `_NOTADEVCREDITO + _SERVICOSDEV`, **OU** (`RDOCTIP` pertence a
`_NFVENDA_CLI` **E** `RVAL < 0`). Fonte: `ganlib3.prg:48839-48841` e equivalentes.

Quando `FLIBCRED->FILLIB == "TT"`, a filial de liberação exibida é fixa **"VTEX"** em vez de buscar
o nome da filial em `SPARAMTO` (`ganlib3.prg:48846-48847`) — confirma que `"TT"` é um valor sentinela
reservado para liberação via Gift Card VTEX, não uma filial real.

### 1.5 Relatório de liberações — `Libera_Credito_Relatorios()` (`ganlib4.prg:68740-68899`)

Acesso controlado por régua própria: se o usuário não está listado em `_RelLibCredito`, o sistema
recusa com **"Acesso negado ao usuario"** (`ganlib4.prg:68764-68767`) — ou seja, mesmo um usuário
com alçada de liberação pode não ter acesso ao relatório consolidado (são permissões
independentes). O relatório filtra por faixa de data de liberação, faixa de filial e,
opcionalmente, um gerente específico (só disponível para quem está na régua `_gregional`, é MASTER,
ou passou `lTotal`); e por situação do crédito: **N**ão utilizado (liberado e TCREC ainda não
baixado), **U**tilizado (baixado) ou **T**odos. A checagem de "utilizado" é feita
reconsultando TCREC via `LocalizaTcrec()` (`ganlib4.prg:68903-68948`), não por um campo próprio em
FLIBCRED — ou seja, FLIBCRED nunca é atualizado após a liberação; o status de uso é sempre derivado
do TCREC no momento da consulta.

**[BUG POTENCIAL — sinalizar para validação humana]**: no ramo Oracle deste relatório há um erro de
sintaxe SQL aparente em `ganlib4.prg:68863`: `cSqlfilbcret += " AND trim(usrlib() <> ? ORDER BY ..."`
— nome de variável errado (`cSqlfilbcret` em vez de `cSqlflibcred`, então a concatenação se perde) e
parênteses desbalanceados (`trim(usrlib()` abre dois parênteses e fecha um). Isso indica que o filtro
por gerente (`cGerente`) está **quebrado** no caminho Oracle deste relatório — precisa ser validado
em produção antes de portar a regra ("o relatório Oracle atual filtra por gerente corretamente?").

### 1.6 `Gera_Net_Mail_Liberacao_credito()` — notificação (`ganlib4.prg:68595-68737`)

Após qualquer liberação (manual via alçada ou automática de refaturamento), dispara e-mail
(`ger_mail`) para um grupo de distribuição determinado pela régua `_NETMAIL<TABELA>` (uma régua por
código de tabela/loja de origem da venda — o `Do Case` legado com ~90 filiais hardcoded está todo
comentado no código atual, substituído pela régua dinâmica). O envio inteiro é opcional, controlado
pela régua `_ENVNETLIBCRED` (deve conter `"S"`). Corpo do e-mail (texto literal, `ganlib4.prg:68716-
68724`):
```
Liberacao de credito de devolucao:
A nota fiscal de devolucao : <emp>.<filial>.<docnum>.<serie>
Do tipo....: <doctip> Da tabela: <tabela>
Do cliente.: <codcli> - <nome>
No valor de: <valor>
Foi liberada para utilizacao do credito no dia : <dtlib>   Hora:<hrlib>
Na filial: <fillib> - Pelo usuario: <usrlib> - UNIX: <login-unix>
** REFATURAMENTO **        (apenas quando liberado automaticamente por caixa_lib.prg)
```
A linha `** REFATURAMENTO **` é o único indício no e-mail de que a liberação foi automática
(via `caixa_lib.prg`) em vez de manual (via `libera_credito.prg`/API) — útil para quem for desenhar
auditoria/logs equivalentes no sistema novo.

### 1.7 `acc_liberaorm.prg` — confirmação de que **não** é FLIBCRED

Reli o arquivo (já documentado no levantamento do módulo Trocas) especificamente à procura de
qualquer toque em FLIBCRED: **não há nenhuma referência à tabela FLIBCRED em `acc_liberaorm.prg`**.
A rotina libera uma **ORM** (Ordem de Retorno de Mercadoria, tabela `FTROCAS_ORM`) vinculada a uma
"NF TP" (nota de troca/chave temporária), desvinculando-a (`RKEYNF_TP`/`RKEYPED_TP` esvaziados) e
baixando o TCREC correspondente com `RUSERBX := "SISTEMA"` diretamente — sem passar por
`LiberarCredito()` e sem gravar FLIBCRED. **[INFERÊNCIA]**: portanto essa baixa de TCREC feita por
`acc_liberaorm.prg` fica **fora do relatório de liberações de crédito** (`Libera_Credito_Relatorios`)
e fora de `RetStatusCred`, porque nunca é registrada em FLIBCRED — é uma baixa direta "de sistema",
não uma "liberação de crédito" no sentido usado pelo restante deste documento. Vale confirmar com o
time de negócio se isso é intencional (baixa técnica sem necessidade de alçada, por já ter havido
conferência da ORM) ou lacuna de auditoria.

---

## 2. Ocorrências de Cobrança/Atendimento (FP_OCORR)

### 2.1 Cadastro de ocorrência — `IncluirOcorrencia()` (`ganlib3.prg:3772-4200+`)

Função central, chamada tanto do módulo de produtos (`cTipo == "P"`) quanto de serviços
(`cTipo == "S"`, correlacionando por `nChaveServico`/`PCHAVESERV`). Pontos de negócio relevantes:

- **Catálogo de status é fixo e hardcoded em Harbour** (repetido em pelo menos 3 arquivos —
  `ganlib3.prg:3781-3790`, `ss_gan_ctrlx.prg:544-554`, `ganlib3.prg:4040-4049` dentro da mesma
  função): 10 valores fixos, `PSTATUS` armazena o dígito como caractere:
  | Código | Descrição |
  |---|---|
  | 0 | Sem Status |
  | 1 | Follow up |
  | 2 | Obter Feedback |
  | 3 | Urgente |
  | 4 | Procon |
  | 5 | Cliente Satisfeito |
  | 6 | Cliente Insatisfeito |
  | 7 | Problema Fast Shop |
  | 8 | Para Fabricante |
  | 9 | Cliente Ausente |

- **Código de ocorrência `"K1"` é bloqueado para novo lançamento**: `If cx1=="K1" → MyAlert("Ocorrencia
  K1 bloqueada para uso !")` (`ganlib3.prg:3888-3891`). O catálogo de códigos em si vive na tabela
  `FC_OCORR` (não detalhada aqui — fora do escopo de tabelas pedido), mas o bloqueio de `"K1"` está
  hardcoded no Harbour, não na tabela de cadastro — ou seja, é impossível desabilitar/reabilitar
  esse código sem alterar código-fonte. **[INFERÊNCIA]**: `"K1"` provavelmente foi um código
  descontinuado/substituído; recomenda-se confirmar com negócio o significado antes de portar a
  regra (pode ser regra morta se o código nunca mais existir em FC_OCORR).

- **Detalhamento textual é obrigatório com tamanho mínimo**: o campo `PDET1` (linha 1 de texto livre)
  só é aceito preenchido, e cada linha adicional (`PDET2..4`) exige mínimo de 10 caracteres
  (`len(alltrim(...))>10`) quando preenchida, **a menos que** o usuário seja MASTER ou esteja
  hardcoded na lista de exceção `"LUCIA PAULO " + regua("_assadmest2")` (`ganlib3.prg:3996-3999,
  4009-4012` e variante Oracle) — resquício de regra por-nome-de-usuário que a Fase 2 de outro
  levantamento (Cadastros) já sinalizou como padrão recorrente de "hardcode de usuário" no sistema.
- **Se todos os 4 campos de detalhe ficarem vazios, o registro recém-criado é excluído** na hora, com
  mensagem **"OCORRENCIAS ELIMINADAS POR FALTA DE DETALHES..."** (`ganlib3.prg:4019-4022` e
  `4144-4148`) — ou seja, FP_OCORR nunca fica com registro "vazio": ocorrência sem detalhamento não
  é uma ocorrência.
- **Pergunta de resolução**: se a ocorrência ainda não tinha `PDTSOL` preenchido, pergunta **"Esta
  Ocorrencia foi resolvida [s/n] ?"**; se sim, grava `PDTSOL := Date()` (data de solução). É esse
  campo (`PDTSOL` vazio vs. preenchido) que determina se a ocorrência aparece como "P"endente ou
  "R"esolvida nas listagens (`if(empty(pdtsol),"P","R")` — usado em `ss_gan_ctrlx.prg:1608` e
  `ganlib3.prg:3822`).
- **Edição por usuário MASTER**: usuários MASTER podem reabrir/editar uma ocorrência já existente
  (ramo `ElseIf MASTER`, `ganlib3.prg:4071+`), mas antes disso fazem um `loc_reg()` (lock otimista)
  — se outro usuário já está com o registro travado, bloqueia com **"Registro sendo utilizado por
  outro usuario. Tente mais tarde."** (`ganlib3.prg:4076`).
- **Código `"RA"` dispara captura de hora de ligação/entrega e nome dos ajudantes de entrega**:
  quando `fc_ocorr->ccod=="RA"` (provável "Romaneio/Recebimento Assinado" ou similar — **[INFERÊNCIA]**,
  significado exato não confirmado no código, só o comportamento), o sistema grava
  `PHRLIG := left(time(),5)` e, criticamente, **`PAJUD1 := fromnom->najudante1` e
  `PAJUD2 := fromnom->najudante2`** — os nomes do **1º e 2º ajudante da equipe de entrega**
  (tabela `FROMNOM`, romaneio de entrega), e depois pede ao usuário a hora de entrega (`cphrent`),
  gravando em `PHRENT` (`ganlib3.prg:3972-3988`).

### 2.2 Correção à documentação de dados: `PAJUD1`/`PAJUD2` **não são campos jurídicos**

O documento `data-model/08-...md` (seção FP_OCORR) descreve `PAJUD1`/`PAJUD2` como
*"Indicadores/observações de encaminhamento jurídico (ajuizamento)"*, marcado como
**[INFERÊNCIA]** de baixa confiança por falta de contexto de uso. A leitura do corpo de
`IncluirOcorrencia()` (`ganlib3.prg:3975-3976`) **desmente essa inferência**: os campos recebem
literalmente `FROMNOM->NAJUDANTE1` e `FROMNOM->NAJUDANTE2` — ou seja, **"P.AJUD1/2" = "Ajudante 1/2
da entrega"** (nomes dos ajudantes do caminhão de entrega que atenderam a ocorrência), sem qualquer
relação com processos jurídicos/ajuizamento. **Correção a propagar para o documento de dados** antes
de qualquer reimplementação em Java, para não criar um campo `ajuizamentoIndicador` inexistente na
regra real.

### 2.3 `ReplJustCanc()` — efeito colateral em outra tabela (`ganlib1.prg:74067-74101`)

Chamada ao final do cadastro de uma ocorrência (`ganlib3.prg:4064`), grava **também** um registro na
tabela **`FOCORRNFP`** (não solicitada neste levantamento, citada apenas como acoplamento): comentário
no código diz *"Função para gravar a justificativa de cancelamento para a NFP - Modelo 1A"* — ou
seja, toda vez que uma ocorrência de produto é cadastrada/atualizada, o sistema também replica
código+descrição da ocorrência como "justificativa de cancelamento" possível da Nota Fiscal Paulista
associada ao pedido (por `N1`/`C1` — número/série de NF correntes na tela), independentemente de a
ocorrência ter relação real com cancelamento fiscal. **[INFERÊNCIA]**: parece ser um mecanismo de
auditoria fiscal genérico que reaproveita qualquer ocorrência como possível justificativa — merece
confirmação com o time fiscal antes de decidir se deve ser replicado 1:1 no sistema novo.

### 2.4 Duas famílias distintas de "ocorrência" no sistema — não confundir

O grep por "ocorrência" no módulo de atendimento (`ss_gan_ctrlx.prg`) encontrou **duas funções**
homônimas na intenção, mas tecnicamente independentes:
- **`IncluirOcorrencia()`** (seção 2.1) — grava em **FP_OCORR**, é a ocorrência de atendimento ao
  cliente cadastrada manualmente por um atendente (SAC/loja), com código, status e texto livre.
- **`ExibeOcorrenciaEntrega()`** (`ganlib3.prg:5375-5510+`) — **não usa FP_OCORR em nenhum momento**.
  Consulta as tabelas **`STATUS_PEDIDO`** (rastreamento tradicional, join com `TAB_DP_PEDIDO` para
  pedidos de MarketPlace) ou **`omnilink.tracking`** (rastreamento via integração com operador
  logístico Omnilink) para exibir o histórico de eventos de **rastreamento de transporte/entrega**
  (status de tracking do transportador), incluindo mensagem própria quando não há nada a mostrar:
  **"Nao localizei ocorrencias de entrega para este pedido!"** (`ganlib3.prg:5472`, apenas no
  fluxo MarketPlace).

**[INFERÊNCIA]**: ao reimplementar em Java, tratar como dois bounded contexts/entidades diferentes
— "Ocorrência de Atendimento" (FP_OCORR, criada por humano) vs. "Evento de Rastreamento de Entrega"
(STATUS_PEDIDO/omnilink.tracking, criado por integração automática de transportadora) — mesmo que a
tela chame ambas genericamente de "ocorrência".

### 2.5 Divergência de chave observada na documentação de dados (não resolvida aqui)

A documentação de dados já registrava a divergência entre a chave de 5 segmentos confirmada em
`gan_23f.prg`/`canc_dev.prg` (`PEMP+PFIL+PPED+PTAB+PFGQ`) e uma chave mais longa observada em
`ganlib2.prg:79679`. Este levantamento **não leu** `ganlib2.prg` na região de linha 79679 (fora do
escopo de busca por palavras-chave do sub-tema atual) — mantém-se a recomendação anterior de
validação humana sobre se há uma ordem alternativa de FP_OCORR ou tabela distinta reaproveitando o
alias.

---

## 3. Liberação de NF de Entrada para Pagamento (ENTLIB / DETENTLIB)

Existem **três rotas independentes** que gravam ENTLIB — nenhuma delas é a "recepção física de
mercadoria" isolada; todas representam o momento em que uma NF de fornecedor passa a ser considerada
apta a seguir para conferência/pagamento.

### 3.1 Rota automática — validação EDI/XML em lote (`ganlib2.prg`, `EDI_ValidaNF`/`EDI_LiberaNF`)

Este é o caminho principal de negócio (processamento em lote, cron), operando sobre a tabela
**`CABENT`** (cabeçalho de NF de entrada recebida via XML/EDI, ainda não confirmada) com estado
`STATUS` controlado por `EDI_StatusNota()` (`ganlib2.prg:60501-60558`), que também grava histórico
em `LOG_ST_NF`. Estados possíveis (comentário literal do código, mesmo vocabulário usado por
`expirar_pedidos.prg` — ver seção 5):
```
P  Pendente          Pendente de liberação devido a alguma inconsistência
L  Liberado          Nota Fiscal bate com o pedido e pendente de agendamento
A  Agendado          Nota Fiscal agendada após a liberação
T  Recebido Total    Nota Fiscal Recebida
R  Recebido Parcial  Nota Fiscal Recebida e Devolvida Parcialmente
J  Rejeitada         Nota Fiscal Totalmente devolvida
S  No Show           Cancelada pelo Comercial
C  Cancelada         Rejeitado o arquivo da Nota Fiscal
```

`EDI_ValidaNF()` (`ganlib2.prg:58991+`) varre `CABENT` com `STATUS = "P"` (ou por faixa de data) e,
para cada registro, chama `ProcessaCABENT_ValidaNF()` (`ganlib2.prg:59100+`), que aplica uma
sequência de validações **de cabeçalho** (classe `"C"` no array `aNFOcor` — bloqueiam a liberação
inteira da NF) e **de item** (classe `"D"` — bloqueiam apenas o item, mas ainda impedem a liberação
da NF completa). Mensagens literais encontradas (todas usadas para popular a tela/relatório de
pendências de liberação de NF):

**Nível cabeçalho ("C")**:
- `"NOTA FISCAL JA LIBERADA PARA ESTE FORNECEDOR"` — já existe ENTLIB para o mesmo CNPJ+NF+data de
  emissão, mas com sequência de NF (`SEQNF`) diferente.
- `"FORNECEDOR NAO LOCALIZADO"` — CNPJ da NF não bate com nenhum `SCADGER`.
- `"NF SEM NUMERO DO PEDIDO DE COMPRA"` — XML chegou sem vínculo a pedido.
- `"ITENS DA NOTA FISCAL NAO ENCONTRADAS"` — sem itens no XML/lote.
- `"NAO ENCONTROU COMPOSICAO NO PEDIDO"` — itens da NF não casam com a composição esperada do pedido.
- `"ITENS NAO PERTENCEM AO PEDIDO"`.
- `"ITENS COM PENDENCIAS"`.
- `"PENDENTE ANALISE DO FISCAL. INCONSISTENCIA NO XML"`.
- `"NOTA FISCAL REPROVADA. INCONSISTENCIA NO XML VALIDAR COM FISCAL"`.
- `"NOTA FISCAL OK, AGUARDANDO LIBERACAO"` — caso de sucesso (não é erro; sinaliza que passou nas
  validações de cabeçalho e está pronta para liberação/agendamento).

**Nível item ("D", associado ao EAN do produto)**:
- `"CODIGO EAN NAO EXISTENTE"`.
- `"PRODUTO NAO CADASTRADO"`.
- `"NAO LOCALIZADO O COD.DE BARRAS DO PROD. <código>"` (duas ocorrências, provavelmente dois ramos
  de composição de kit/conjunto).
- `"ITEM NAO LOCALIZADO NA ORDEM DE COMPRA"`.
- `"CST A DE PRODUTO IMPORTADO DESTINADO A <filial>"` — regra fiscal específica (PPM1237, "Novo CD
  ES ECOMMERCE X4") sobre CST (Código de Situação Tributária) de produto importado, condicionada à
  filial de destino.
- `"ALIQUOTA DO PRODUTO DIFERENTE DE 7% DESTINADA A <filial>"` — mesma iniciativa PPM1237: valida
  que produtos destinados a uma filial específica tenham alíquota de ICMS de 7%.
- `"CARGA TRIBUTARIA DO PRODUTO DIFERENTE DE 7% DESTINADA A <filial>"`.

**[INFERÊNCIA]**: as três últimas mensagens (CST/alíquota/carga tributária "7%") são regras de
substituição tributária/regime especial ligadas a um centro de distribuição específico do Espírito
Santo ("ES ECOMMERCE X4") — antes de generalizar essa validação no sistema novo, confirmar com o
fiscal se a alíquota "7%" é uma constante de negócio válida indefinidamente ou depende de legislação
estadual vigente (risco de virar regra "morta"/desatualizada se portada como constante fixa).

Somente quando a NF passa por todas as validações de cabeçalho e item sem nenhuma ocorrência de
classe `"C"` é que `ProcessaCABENT_LiberaNF()` (`ganlib2.prg:59944+`) grava efetivamente ENTLIB:
apaga qualquer ENTLIB pré-existente para a mesma chave (`CNPJ+NF+DtoS(DTEMISSAO)`, com log via
`GeraLog()`) e recria com todos os dados do `CABENT` (pedido de origem, fornecedor, datas, CFOP,
frete, chave de acesso NF-e, flag `SUMARIZADO`) — fonte: `ganlib2.prg:60009-60073`.

### 3.2 Rota manual — `LiberaEntradaNFManual()` (`ganlib1.prg:77609-77760+`)

Usada para lançamento manual de NF de entrada que não passou pelo fluxo EDI padrão (o comentário do
cabeçalho da função cita explicitamente o caso `"QR"` — Retorno de Conserto). Parâmetros de entrada
já vêm prontos (filial, NF, série, tipo de documento, data de emissão, fornecedor, CFOP, frete e
array de itens pré-montado por `MontaItensEntrada()`). Regra de idempotência: se já existe ENTLIB
para o mesmo CNPJ+NF+data de emissão, **recusa** com **"NF ja cadastrada para esse fornecedor !"**
(`ganlib1.prg:77641-77643`) — ao contrário da rota EDI (3.1), que apaga e recria, esta rota manual
**não sobrescreve**; é preciso primeiro remover a NF existente por outra tela para relançar.
`CONFNSERIE` (indicador de item controlado por número de série) é calculado a partir do **primeiro
item** do array recebido (`!empty(paItens[1,11])`, `ganlib1.prg:77661-77662`) — regra simplificada:
assume que, se o primeiro item da NF é serializado, a NF inteira é tratada como "conferência por
número de série", mesmo que outros itens da mesma NF não sejam.

### 3.3 Rota de cross-docking / carga — `LiberaTSCarga()` (`gan_1.prg:86036-86230+`)

Libera em lote as NFs previamente marcadas em `LancaPreNFTS()` para formar uma carga de
transferência entre CDs (cross-docking, "TS"). Regra de bloqueio explícita: **notas do tipo `"T1"`
não podem ser liberadas por esta rota** — mensagem **"&lt;chave&gt;: Tipo de nota T1 nao permitido!! Para
entrada na filial destino, utilizar a opcao de entrada Venda Loja -&gt; Recepcao"**
(`gan_1.prg:86064-86065`); a NF é removida automaticamente da lista de pré-lançamento quando isso
ocorre. Assim como a rota EDI, apaga e recria ENTLIB/DETENTLIB existentes (idempotente por
reprocessamento). `CONFNSERIE` aqui é calculado de forma diferente da rota manual: verifica se o
`STIPDOC` da NF de origem (`FRSAID`) está listado na régua `_LIBERATIPOCARGA`
(`gan_1.prg:86104`) — ou seja, aqui a decisão é por **tipo de documento cadastrado em régua**, não
por inspeção do primeiro item.

### 3.4 Quem pode liberar

Nas três rotas, o campo `USRLIB`/`ENTLIB->USRLIB` é sempre `sen_nome` (usuário logado no terminal),
sem verificação de alçada/régua específica encontrada nas funções de gravação lidas — a autorização
de acesso à tela/rotina em si (menu GAN correspondente) é o único controle de acesso identificado.
**[VALIDAR COM NEGÓCIO]**: diferentemente da liberação de crédito (seção 1), que tem alçada por
tabela/filial explícita e auditável em relatório próprio, não foi encontrado controle de alçada
equivalente para liberação de NF de entrada — se este controle existe, provavelmente está apenas no
cadastro de permissão de tela do GAN (fora do escopo de leitura deste levantamento) e precisa ser
levantado à parte antes de definir o modelo de autorização do sistema novo.

---

## 4. Fila de Expedição/Entrega Pendente (EPEND)

### 4.1 Critério de entrada na fila

EPEND é povoada logo após a emissão da NF de saída, através da função central
**`Grava_epend_separacao()`** (`ganlib4.prg:75381-75416`), chamada a partir de pelo menos três pontos
de emissão fiscal (`ganlib1.prg:27090`, `ganlib3.prg:13585/13610`, `gan_23f.prg:78790/78816`).
Condição observada no ponto de chamada de `ganlib3.prg:13561-13566` (contexto de reemissão/
restauração após cancelamento de devolução, mas a mesma condição é a regra geral de elegibilidade
para a fila):
- O tipo de documento da NF (`STIPDOC`) está entre os tipos configurados na régua `_NFENTREGA_CLI`
  mais os literais `"RU"` e `"VN"` (venda em loja/retirada) — ou seja, apenas tipos de NF de entrega
  ao cliente entram na fila.
- A NF ainda não foi despachada/entregue (`Empty(frsaid->sdtsai) .and. Empty(frsaid->sdtee)`).
- O pedido associado (`FCPED_AT`) está marcado como **retirada/entrega por frota própria**, via
  `EhRetira(fcped_at->cretira)` — que retorna verdadeiro quando o texto do campo `CRETIRA` contém a
  palavra `"RETIRA"` (retirada em loja pelo cliente) ou `"PROPRIO"` (entrega por frota própria da
  Fast Shop) (`ganlib2.prg:72165-72169`). **Entregas por transportadora terceirizada não entram em
  EPEND** — seu rastreamento é feito por outro mecanismo (seção 2.4, `STATUS_PEDIDO`/
  `omnilink.tracking`).

`Grava_epend_separacao()` também é condicionada, na tela de checkout de venda (Fase 4, régua-flag
`GANEMP->GLOG_FLV = "S"` por loja — `FilUtilizaCheckPoint()`, `ganlib4.prg:75429-75443`), à existência
de uma "tela de separação de produto" ativa naquela filial — mas isso controla apenas se o
**checkpoint de tempo de separação** é registrado (`CheckPoint()`), não se o item entra ou não na
fila EPEND.

### 4.2 Espelho em `ESTOQ.NFPEND`

Toda vez que um item entra na fila (seja pela emissão normal, seja pela restauração após
cancelamento em `ganlib3.prg:13600-13604`), o campo `ESTOQ->NFPEND` (quantidade "reservada por NF
pendente de entrega") daquele produto/filial é **incrementado** na mesma proporção
(`estoq->nfpend += hRegFRSCOMP:rsqte`). Este é o mecanismo de reserva de estoque físico: a mercadoria
já baixou do estoque disponível para venda, mas ainda está fisicamente retida aguardando expedição —
EPEND é a fila "visível" (por NF/item) e `ESTOQ.NFPEND` é o agregado (por produto/filial) usado em
disponibilidade de estoque. **[INFERÊNCIA — confirmar]**: não foi encontrado, dentro do escopo lido,
o ponto exato em que `ESTOQ.NFPEND` é incrementado na criação **original** (não-restauração) de um
item EPEND — apenas o ponto de restauração (`ganlib3.prg:13600-13604`) grava esse incremento
explicitamente ao lado da chamada de `Grava_epend_separacao()`. É plausível que o incremento
original aconteça em outro ponto do fluxo de emissão da NF (fora do escopo de busca por
"epend"/"flibcred"/"entlib" deste levantamento) — recomenda-se confirmar antes de replicar a regra
de estoque reservado no sistema novo.

### 4.3 Critério de saída da fila — baixa de expedição

A baixa acontece em `api-expedition.prg`, função **`postShipProduct()`** (endpoint do App do
Vendedor/logística, em torno da linha 560-616), no momento em que a expedição confirma o despacho
físico do produto:
1. Lê todos os registros de EPEND daquela NF (`PEMP/PFIL/PNF/PSERIE`).
2. Para cada um, **decrementa** `ESTOQ.NFPEND` na mesma quantidade (`nfpend = nfpend - pqte`) —
   espelho exato do incremento da seção 4.2.
3. **Apaga** os registros de EPEND daquela NF (`DELETE FROM epend WHERE ...`) — a fila nunca mantém
   histórico de itens já entregues; a "saída da fila" é uma exclusão física, não uma mudança de
   status.
4. Atualiza `FRSAID` com a data/hora efetiva de saída e entrega (`SDTSAI`, `SDTEE`, `SHRDOC`).
5. Dispara **`RecR_IFRS15()`** — grava a data efetiva de entrega para fins de **reconhecimento de
   receita conforme IFRS15** (comentário do próprio código-fonte, `RFS36986`: *"gravar no cockpit a
   data efetiva da entrega Req 2"*). **Achado relevante para o time contábil/fiscal**: no GAN atual,
   a receita da venda só é reconhecida contabilmente (IFRS15) no momento em que o item sai da fila
   EPEND (entrega confirmada), não no momento da emissão da NF/venda. Isso é uma regra de negócio
   contábil crítica que deve ser preservada explicitamente na reimplementação — não é um detalhe
   incidental do PDV.
6. Dispara **`Cashback_EntregaEfetiva()`** — o crédito de cashback ao cliente (projeto "PPM0754")
   também só é efetivado na confirmação de entrega, não na venda.
7. Caso a NF seja do tipo `"VN"` (venda em loja com cupom fiscal) e tenha `SCUPON` preenchido, o
   cupom associado também é baixado neste momento.

Também há uma segunda rota de exclusão de EPEND em `api-expedition.prg` (função por volta da linha
1967-2024, provavelmente `postDelivery`), com lógica equivalente: para cada item apagado, chama
`enfpend(...)` (não detalhada — provavelmente log de movimento de estoque) e `deleta_epend_log()`
antes do `DELETE`, e grava log condicional pela régua `_EPEND_LOG`.

### 4.4 Consulta pelo App do Vendedor — `getExpeditionPending()` (`api-expedition.prg:15-179`)

Lista, para um vendedor (`svend`) e uma tabela de venda, as NFs com item pendente em EPEND que sejam
efetivamente "retirada" (filtra de novo por `EhRetira(cretira)`, reforçando a regra da seção 4.1),
excluindo filiais da régua `_FILSOCD` e produtos com código iniciado em `"99"` (produtos genéricos/
serviço — convenção observada em outras partes do sistema) e pedidos Click&Collect
(`ccodtabor <> "CC"`). Para cada item, sinaliza se requer captura de número de série/IMEI
(`productImeiCapture`, cruzando com `HEX_RES`) e, se sim, verifica também se há serviço AppleCare
vinculado (`TemServicoAppleCareVinculado`) — regra específica de captura de dados extras para
produtos Apple com plano de proteção.

---

## 5. Expiração de Pedido de Compra e de NF (`expirar_pedidos.prg`)

Rotina batch (cron, `sen_nome := 'EXPIRAR_PC'`), com guarda de execução única
(`!IsRunning("expirar_pedidos.xhb")`, `expirar_pedidos.prg:26`) — não roda em paralelo consigo
mesma. Duas fases independentes: `ExpirarPedidosNaoAtendidos()` (pedidos de compra) e `Expirar_NF()`
(NFs agendadas viram "No Show").

### 5.1 Máquina de estados de `JCADOC->OCSTATUS` usada pela expiração

Comentário literal no cabeçalho da função (`expirar_pedidos.prg:44-54`):
```
1  PENDENTE_APROVACAO
2  APROVADO_PARA_ENVIO_AO_FORNECEDOR
3  ENVIADO_AO_FORNECEDOR
4  RECEBIDO_PELO_FORNECEDOR
5  ENTREGUE_PARCIALMENTE
6  ENTREGUE_POR_COMPLETO   -- nunca remetido para expiração
7  EXPIRADO
8  CANCELADO               -- nunca remetido para expiração
```
Pedidos com status `6`, `7` ou `8` são ignorados de saída (`Str(jcadoc->ocstatus,1) $ "678"`,
`expirar_pedidos.prg:151`). Nenhum pedido é avaliado sem uma "régua" configurada
(`_prc_expirar_pedidos`) com data menor que a data corrente, e a NF de emissão do pedido
(`OCDT`) deve ser posterior ou igual à data da régua — ou seja, a régua funciona como uma "data de
corte" abaixo da qual a expiração automática nem começa a avaliar (proteção contra rodar a expiração
sobre pedidos antigos legados na primeira ativação da régua, por exemplo). Fornecedores ausentes da
tabela `LIMITE_PEDFOR` **nunca** são expirados automaticamente — a tabela funciona como uma
allow-list implícita: sem limite de dias cadastrado por fornecedor, o pedido fica congelado
indefinidamente (`expirar_pedidos.prg:174-180`).

### 5.2 Regras por status (prazos vêm de `LIMITE_PEDFOR`, por fornecedor)

- **Status 1 (Pendente de Aprovação)** → prazo `AG_APROV`. Se `data do log de status 1 + AG_APROV <
  hoje`, expira **incondicionalmente** todos os itens do pedido e o próprio pedido (não há checagem
  de NF pendente aqui — o pedido nunca chegou a ser enviado ao fornecedor).
- **Status 2 (Aprovado para envio)** → prazo `AG_ENVIO`. Regra explicada em comentário do próprio
  código: *"Eh necessario Verificar as notas, devido a pedidos que sao enviados ao fornecedor de
  forma MANUAL e esses pedidos podem voltar como NF's sem que o fornecedor tenha nos enviado o OR"*
  — mesmo neste status "pré-envio", pode já existir NF de entrada recebida manualmente; por isso,
  cada item só expira se `VerificaNotasFiscais()` (seção 5.3) confirmar que não há NF pendente. O
  pedido só expira por inteiro se **todos** os itens expiraram (`lExpirarPedido .and.
  nExpirouItem>0`) — um único item com NF pendente impede a expiração do pedido inteiro.
- **Status 3 (Enviado ao Fornecedor)** → prazo `AG_OR` (aguardando Order Response do fornecedor).
  Mesma lógica do status 2 (checa só NF, não OR), mas com `Exit` no primeiro item não expirável (sai
  do laço mais cedo — otimização, mesma regra de negócio).
- **Status 4 (Recebido pelo Fornecedor)** → prazo `P_MX_DT_OR`. Aqui a checagem é em duas etapas por
  item: primeiro `VerificaOrderResponse()` (o fornecedor respondeu com uma data de entrega no OR
  há tempo suficiente?), e só se isso passar, `VerificaNotasFiscais()`. Se o item não tem OR
  encontrado em `ORDER_RESP`, a ausência de OR **não impede** a expiração (`lRet:=.T.` quando
  não encontra o par pedido+produto — `expirar_pedidos.prg:877-879`) — ou seja, "sem OR" é tratado
  como "não há impedimento", diferente de "OR não vencido" (que impede).
- **Status 5 (Entregue Parcialmente)** → prazo `P_ULT_REC` (dias após o último recebimento parcial,
  `PDTULTREC`). **Não expira o pedido em si** (comentário explícito: *"NAO ha necessidade de expirar
  o pedido"*) — apenas os itens individuais que já passaram do prazo desde o último recebimento
  (ou nunca tiveram recebimento) são expirados, um a um, sem holismo sobre o pedido inteiro.

Em todos os status, um item já totalmente atendido/expirado/recebido anteriormente
(`NaoAtenExpRecAnt()` — soma de `PQTECANC1+PQTEEXP1+PQTEREC1 >= PQTE`) é pulado, para não processar
duas vezes o mesmo item (`expirar_pedidos.prg:1079-1085`).

### 5.3 `VerificaNotasFiscais()` — o "portão" que impede expiração indevida (`expirar_pedidos.prg:1125-1219`)

Para cada item de pedido candidato à expiração, busca em `DETENTLIB` todas as NFs relacionadas
(por CNPJ do fornecedor + pedido + EAN do produto). Se **não encontrar nenhuma NF**, considera que
pode expirar (`lExpirarItem:=.T.` por padrão). Se encontrar, para cada NF chama `SituacaoNF()`
(movida para `ganlib5.prg` conforme comentário em `expirar_pedidos.prg:844-846`) para saber se está
`"L"` (Liberada) ou `"A"` (Agendada) — apenas estes dois estados são avaliados para prazo; qualquer
outro estado (Recebida/Rejeitada/etc.) **não é tratado neste laço** (o `If cNotaAL=="L" .or.
cNotaAL=="A"` filtra; fora disso, o `For` simplesmente segue para a próxima nota sem alterar
`lExpirarItem`, o que na prática mantém o valor default `.T.` se nenhuma nota "L"/"A" for
encontrada). Usa dois prazos diferentes da tabela de limites por fornecedor conforme o estado:
`P_NF_LIB` (dias após liberação) para `"L"`, `P_NF_AGE` (dias após agendamento) para `"A"`. Se a
data de liberação/agendamento (`F_Log_St_NF`, busca em `LOG_ST_NF`) não for encontrada, **impede**
a expiração do item (`lExpirarItem:=.F.` — trata "NF sem log de status" como bloqueio de segurança,
não como "livre para expirar"). Basta **uma única** NF ainda dentro do prazo (ou sem data de
liberação/agendamento localizada) para impedir a expiração de todo o item — `Exit` sai do laço
assim que a primeira NF bloqueante é encontrada.

### 5.4 Efeito da expiração sobre o item (`ExpirarItem()`/`ExpiraItemSQL()`, linhas 1003-1069)

`PQTEEXP1 := PQTE - (PQTECANC1 + PQTEEXP1 + PQTERE C1)` — ou seja, a quantidade expirada absorve
**todo o saldo ainda não cancelado nem recebido** do item (não é incremental/parcial: cobre de uma
vez o que sobrou). `PDTEXP := data corrente`. Cada alteração é logada em `Grava_Log_Supply()` (tabela
de log do módulo Supply, fora do escopo de tabelas deste levantamento) com valor anterior e novo,
tanto para `PQTEEXP1` quanto para `PDTEXP` — auditoria completa por campo.

### 5.5 Efeito da expiração sobre o pedido (`ExpirarPedido()`, linhas 977-992)

Chama `EDI_StatusPedido(nfir, nNumPed, "JCADOC", 7)` — que troca `OCSTATUS` para `7` (EXPIRADO) e
grava o log de status equivalente ao `EDI_StatusNota` visto na seção 3.1, mas para pedidos
(tabela `LOG_ST_PEDIDO`, já referenciada em `Log_Status_Pedido()`). O próprio código documenta que
a alteração direta de `OCSTATUS` foi **removida daqui** em 2012 porque `EDI_StatusPedido()` já faz
essa troca internamente (comentário: *"24/04/2012 luisrps - já faz esta ação na
edi_statuspedido"*, linhas do trecho comentado 986-990) — **nenhum efeito sobre reserva de estoque
ou crédito é executado nesta função**: a expiração de pedido de compra é puramente um evento de
mudança de status + log; não há liberação/estorno de reserva de estoque ou de crédito associada
encontrada no corpo desta rotina. **[VALIDAR COM NEGÓCIO / PRÓXIMO PASSO DE INVESTIGAÇÃO]**: como o
escopo original da tarefa perguntava explicitamente "o que acontece com reserva de estoque/crédito
associado" na expiração — a resposta encontrada na leitura deste arquivo é: **nada, diretamente**.
Se existir lógica de liberação de reserva de estoque/OTB associada à mudança para status 7, ela
está dentro de `EDI_StatusPedido()` (não lido neste levantamento — não estava na lista de arquivos
nem apareceu no grep de FLIBCRED/FP_OCORR/ENTLIB/EPEND/expira, pois pertence ao domínio de OTB/
Open-to-Buy) ou é simplesmente inexistente (pedido de compra expirado não gera nenhum estorno
automático de reserva, ficando a cargo de rotina de recálculo periódico de OTB). Recomenda-se
levantamento específico de `EDI_StatusPedido()` antes de decidir a regra de estorno de reserva no
sistema novo.

### 5.6 `Expirar_NF()` — "No Show" automático de NF agendada (`expirar_pedidos.prg:1274-1330`)

Fase separada, documentada em comentário de cabeçalho extenso (histórico: "Cleber La Luna - Projeto
Supply - 28/03/2012"):
> *"Será considerado 'No Show' quando após X dias da data de liberação (COD_STATUS = 1) ou após Y
> dias da data do agendamento (COD_STATUS = 3) não for dada a entrada da nota fiscal em seu
> respectivo CD de destino."*

Prazos vêm de réguas dedicadas (**não** da tabela `LIMITE_PEDFOR` usada na seção 5.1-5.3):
`_DIAS_NO_SHOW_LIBER` (dias após liberação) e `_DIAS_NO_SHOW_AGEND` (dias após agendamento). A
consulta cruza `LOG_ST_NF` (mais recente por CNPJ+NF+data emissão+sequência, via `MAX(SR_RECNO)`
agrupado) com `AG_RECEBNF`/`AG_RECEBITEM`/`AG_RECEBPED`/`AG_RECEBFOR`/`AG_LIMDATA` (módulo de
agendamento de recebimento, tabelas fora do escopo deste levantamento) para encontrar NFs cujo
`ST_ATUA='L'` está velho o suficiente (`DATA_ATUA <= hoje - nDiasLiber`) ou cujo `ST_ATUA='A'` tem
`AG_LIMDATA.DT_AGENDA` velho o suficiente (`<= hoje - nDiasAgend`). Para cada NF encontrada, se
localizar o registro correspondente em `CABENT` (por CNPJ+NF+data emissão+sequência, ordem 2),
chama **`EDI_CancelaNF("S", .T.)`** — que, por analogia com `EDI_StatusNota()` (seção 3.1), muda o
status da NF para `"S"` (No Show) e provavelmente propaga o cancelamento do vínculo com ENTLIB
(não confirmado por leitura direta de `EDI_CancelaNF()`, que não estava no escopo dos arquivos
lidos por completo — **[INFERÊNCIA]**, recomenda leitura de `EDI_CancelaNF()` antes de portar esta
regra 1:1).

---

## 6. Pontos que precisam de validação humana antes de virar código

1. **Bug de SQL no relatório de liberação de crédito (Oracle)** — `ganlib4.prg:68863`, filtro por
   gerente provavelmente quebrado (parênteses desbalanceados, nome de variável trocado). Confirmar
   comportamento real em produção.
2. **Regra de estorno de reserva de estoque/crédito na expiração de pedido de compra** — não
   encontrada em `expirar_pedidos.prg`; pode estar em `EDI_StatusPedido()` (não lido). Levantamento
   complementar necessário antes de decidir o comportamento equivalente no sistema novo.
3. **Bloqueio hardcoded do código de ocorrência `"K1"`** (`ganlib3.prg:3888`) — confirmar com negócio
   se ainda é uma regra válida/ativa ou resquício histórico.
4. **Significado exato do código de ocorrência `"RA"`** que dispara captura de ajudantes de entrega
   (`ganlib3.prg:3972`) — inferido pelo comportamento, não confirmado por nome/descrição no código.
5. **`acc_liberaorm.prg` baixa TCREC diretamente com `RUSERBX := "SISTEMA"`, sem passar por
   FLIBCRED/alçada** — confirmar se essa baixa de crédito de troca deveria (ou não) aparecer no
   relatório/log de liberações de crédito por alçada.
6. **Ponto exato do incremento original de `ESTOQ.NFPEND`** na criação "normal" (não-restauração) de
   um item em EPEND não foi localizado no escopo lido — apenas o incremento no caminho de
   restauração após cancelamento (`ganlib3.prg:13600-13604`).
7. **Semântica de `EDI_CancelaNF()`** ao processar "No Show" de NF (`expirar_pedidos.prg:1324`) não
   foi confirmada por leitura direta — confirmar se ela também limpa/cancela o ENTLIB associado.
8. **Constantes fiscais "7%" hardcoded** nas mensagens de validação de NF de entrada
   (`ganlib2.prg`, iniciativa PPM1237/"ES ECOMMERCE X4") — confirmar validade atual antes de portar
   como regra permanente.
9. **Correção de documentação**: propagar para `data-model/08-financeiro-boletos-pagar-ocorrencias.md`
   a correção de que `FP_OCORR.PAJUD1/PAJUD2` são nomes de ajudantes de entrega
   (`FROMNOM->NAJUDANTE1/2`), não campos de encaminhamento jurídico/ajuizamento como lá inferido.
