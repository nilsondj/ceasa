# Contas a Receber (TCREC) — Liberação de Crédito, Baixa e Aging Financeiro

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do GAN (ERP Fast Shop S.A.),
> banco Oracle. Complementa o levantamento de dados em
> [`data-model/07-financeiro-receber-carne.md`](../data-model/07-financeiro-receber-carne.md)
> (tabela `TCREC`, chaves de ordem 1/3/4/5, campos `R*`). Este documento cobre **regras de negócio**
> do lado de contas a receber propriamente dito: liberação de crédito de devolução por alçada, baixa
> manual/automática de título, aging financeiro e a API de crédito exposta ao site/app.
>
> Pré-requisito já lido e **não duplicado aqui**:
> [`business-rules/01a-cliente-fornecedor-credito.md`](01a-cliente-fornecedor-credito.md), que já
> documenta `credito.prg` (zeragem de limite de crédito do cliente "CONSUMIDOR" e recálculo periódico
> de `RCREDUS`/`RBLOQ_PG` via `Recal_Credito_Cliente`) e os **quatro mecanismos independentes de
> bloqueio de crédito/venda** (manual `RBLOQ`, automático por inadimplência `RBLOQ_PG`, consulta
> SPC/SERASA, bloqueio interestadual `BloqFatInterest`). Este documento assume esse contexto e foca no
> que acontece **depois** que um crédito de devolução já existe em `TCREC` (como negativo) ou que um
> título de venda já existe em aberto: quem pode liberá-lo para uso, como ele é baixado, e como o
> atraso é reportado.
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. Trechos sem confirmação direta no código
> estão marcados **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente.

## Metodologia e escopo efetivo

Leitura integral de `libera_credito.prg` (981 linhas), `movcredito.prg` (210 linhas),
`sustain_agingfinc_financ.prg` (171 linhas) e `api-credit.prg` (1043 linhas, lido por inteiro).
`lista_pend_tcrec.prg` (2357 linhas) foi lido por inteiro, mas o arquivo é **extremamente repetitivo**:
o mesmo bloco de reconciliação título↔caixa é copiado ~6 vezes (uma por combinação de
Oracle/DBF-legado × índice de busca × serviço/NF), então este documento resume o padrão único em vez
de listar cada cópia. `libesbgannet.prg` (605 linhas) foi lido por inteiro e **não contém regras de
contas a receber, liberação de crédito ou baixa** — é uma biblioteca de apoio à integração do site
(ambiente de sessão do site `Ambiente_Internet()`, reserva de estoque para pedidos VTEX/site,
formatação de telefone/CEP e proxies de URL de API de serviço/garantia). É citado ao final apenas
para registrar que foi lido e descartado do escopo, conforme instruído.

Para `ganlib1-6.prg`, grep de `FUNCTION`/`STATIC FUNCTION` filtrado por `tcrec|baixa|libcred|aging|
credito|carfin|inadimpl|bloq_pg|recal_credito|vencto|juro|multa|encargo`, com leitura do corpo das
funções mais diretamente ligadas ao escopo: `RetStatusCred` (ganlib3.prg — máquina de estados do
crédito), `BaixaCred`/`CliPodeGastar` (ganlib2.prg), `cxb_cr_Baixar` (ganlib2.prg — baixa manual de
caixa), `Gera_Net_Mail_Liberacao_credito`/`Libera_Credito_Relatorios`/`LocalizaTcrec`
(ganlib4.prg), `baixaDevEstornoPix` (ganlib6.prg). Funções já cobertas em profundidade no documento
01a (`Recal_Credito_Cliente`, `Retorna_Credito`) não foram relidas — apenas referenciadas.

---

## Liberação de Crédito de Devolução por Alçada (`libera_credito.prg`)

### O que é um "crédito" neste contexto

Um crédito liberável é um registro em `TCREC` com `RVAL < 0` (valor negativo — devolução/troca/
nota de crédito) que ainda não foi baixado (`!RBAIX`) e cujo `RUSERBX` está vazio (ainda não
bloqueado/reservado por outro processo). O programa filtra por tipo de documento: `RDOCTIP` deve
estar nas réguas `_NOTADEVCREDITO` ou `_SERVICOSDEV`, **ou** estar em `_NFVENDA_CLI` com `RVAL < 0`
(`libera_credito.prg:496-498`, mesmo critério repetido em `VerificaAlcadaCredito`,
`LiberarCredito`, `RetStatusCred` e `LocalizaTcrec`). Este é o critério central e único que define
"isto é um crédito de devolução elegível a liberação" em toda a base de código — **[INFERÊNCIA]**:
não há um campo/flag dedicado em `TCREC` para isso; a elegibilidade é sempre recalculada a partir de
`RDOCTIP`/`RVAL` toda vez que é necessária, em pelo menos 5 pontos diferentes do código.

*Fonte: `libera_credito.prg:496-498`, `ganlib3.prg:48839-48841` (`RetStatusCred`).*

### Máquina de estados do crédito (`RetStatusCred`, `ganlib3.prg:48807-48928`)

Um crédito elegível tem exatamente três estados possíveis, calculados dinamicamente (não
persistidos como enum) a partir de `TCREC->RBAIX` e da existência de um registro correspondente em
`FLIBCRED` (tabela de liberações, documentada em `data-model/08-financeiro-boletos-pagar-
ocorrencias.md`, chave `EMP+FILIAL+DOCNUM+SERIE`):

- **`A LIBERAR`**: `TCREC->RBAIX = .F.` e não existe registro em `FLIBCRED` para a chave
  Empresa+Filial+NF+Série. Estado inicial de todo crédito recém-gerado.
- **`LIBERADO`**: `TCREC->RBAIX = .F.` e existe um registro em `FLIBCRED` para a chave. O crédito já
  foi autorizado para uso, mas ainda não foi efetivamente consumido em uma venda/caixa.
- **`BAIXADO`**: `TCREC->RBAIX = .T.`. O crédito já foi utilizado (baixado); se havia registro em
  `FLIBCRED`, os dados de quem/quando liberou são mantidos para exibição histórica.

A função retorna também, por referência (`aVetAux`), a filial de uso liberada
(`FLIBCRED->FILLIB` — texto especial `"VTEX"` quando `FILLIB == "TT"`, indicando liberação para
todas as filiais via integração VTEX), o usuário que liberou (`FLIBCRED->USRLIB`) e a data
(`FLIBCRED->DTLIB`). Existem duas implementações paralelas da mesma lógica — uma via `QueryH` SQL
(Oracle) e uma via `DbSeek` (legado DBF) — seguindo o padrão de migração incremental já observado em
outras partes do sistema (`IsTableOracle("tcrec")` como *feature flag* de runtime).

*Fonte: `ganlib3.prg:48807-48928`.*

### Quem pode liberar — alçada por tabela de preço e filial (`TrazAlcadaCredito`, `libera_credito.prg:608-764`)

Não existe um único perfil "pode liberar crédito"; a alçada é composta por **duas fontes
independentes que se combinam por união (qualquer uma concede acesso)**:

1. **Gerência (`SGANGER`)**: tabela que relaciona usuário → tabela de preço (`GTAB`) → filial
   (`GFIL`) para as quais ele é gerente, com flag `GATIVO`. Regras especiais por tabela:
   - Tabela `"92"` (E-commerce) → usuário vira "Gerente E-commerce": pode liberar crédito para uso
     em **qualquer filial** (`paFiliais := {"TT"}`) (`libera_credito.prg:653-667`).
   - Tabela `"74"` (Corporativo) → usuário vira "Gerente Corporativo": só pode liberar crédito para
     uso restrito à **filial Matriz (`"00"`)** (`libera_credito.prg:659-663`).
   - Qualquer acesso a gerência de tabela automaticamente concede também acesso à tabela `"LC"`
     (Lista de Casamento) (`libera_credito.prg:648-651,689-692`) — **[comportamento suspeito
     preservado]**: não há explicação no código de por que gerência de *qualquer* tabela implica
     acesso a LC; parece uma regra de conveniência histórica sem controle granular.
   - Demais tabelas: acesso restrito às filiais em que o usuário é gerente daquela tabela
     específica (`libera_credito.prg:669-673`).
   - **Master** (`GANSENHA->SNIVEL == "0"`, verificado via senha gerencial) e **gerentes de loja**
     não-regionais (`_gerenteLoja`, excluindo quem está em `_gregional`) recebem acesso irrestrito
     a todas as tabelas e filiais (`"TT"`/`"TT"`) sem precisar de registro em `SGANGER`
     (`libera_credito.prg:631-633`, comentário "RFS29433 - Ajustes perfil de lojas - Conceder acesso
     a liberação para todos os gerentes de loja").
2. **Régua `_ALCADA_CREDITO`** (texto livre, formato `LOGIN-TABELA-FILIAL`, ex.:
   `URBINATI-91-01` ou `URBINATI-TT-TT` para acesso irrestrito): concede alçada adicional por login,
   independentemente de `SGANGER`. Um usuário pode ter múltiplas entradas na régua, cada uma
   adicionando uma tabela/filial à sua alçada; se qualquer entrada usar `"TT"`, o array
   correspondente (tabelas ou filiais) é **resetado e substituído** por `{"TT"}` — ou seja, uma
   entrada com acesso total sobrepõe entradas anteriores mais restritivas já acumuladas
   (`libera_credito.prg:738-745,747-754`).

A verificação efetiva de alçada para uma nota específica (`VerificaAlcadaCredito`,
`libera_credito.prg:532-594`) checa se `RTAB` (tabela de preço da NF do crédito) está na lista de
tabelas do usuário (ou se ele tem `"TT"`) — **a alçada é por tabela de preço da nota, não por
filial da nota**; a filial só entra em jogo depois, ao escolher para qual filial o crédito será
liberado (`cFilialLiberacao`).

*Fonte: `libera_credito.prg:608-764`.*

### Fluxo de liberação (`Libera_Credito_Liberar`, `libera_credito.prg:101-343`)

1. Kill-switch de manutenção: se existir o arquivo `gan.bloq`, a rotina principal (`Libera_Credito`)
   não executa (`msg("BLOQUEIO: ESTAMOS EM MANUTENCAO, fale com o cpd.")`,
   `libera_credito.prg:31-34`).
2. Autenticação obrigatória via `SessionSecurity` logo na entrada da rotina, e **novamente** (senha
   gerencial em tela) antes de confirmar a liberação — duas autenticações no mesmo fluxo
   (`libera_credito.prg:44`, `283-288`).
3. Busca do cliente por 5 critérios alternativos: código, CPF/CNPJ, nome, número de NF, ou **número
   de Lista de Casamento** — neste último caso a rotina consulta `LSTCOBS` por `BCODLST` com
   `BSITUACAO < 5` e usa a noiva (`BNOIVA`) como cliente, rejeitando com `"Lista de Casamento nao
   encontrada."` se não achar, ou `"Codigo [...] nao localizado no cadastro."` se a noiva não tiver
   cadastro em `SCADGER` (`libera_credito.prg:180-193`).
4. `Popula_Grid_Creditos` monta a grade de créditos do cliente (ou de uma NF específica) chamando
   `RetStatusCred` para cada título — exibe filial de liberação, usuário, data e valor
   (`libera_credito.prg:454-525`).
5. Seleção interativa por `achoice` (marca/desmarca com Enter). Ao marcar um crédito já `LIBERADO`,
   o usuário recebe confirmação explícita antes de refazer a liberação:
   > `"Credito ja foi liberado pelo usuario <X> Para uso na filial <Y>. Deseja refazer a liberacao?"`
   (`libera_credito.prg:420-424`) — ou seja, **re-liberar um crédito já liberado é permitido**, sem
   restrição adicional de alçada além da já verificada.
6. **Integração VTEX opcional condicionada a dois fatores simultâneos**: régua `_VTEX_LIBERA_CREDITO`
   contendo `"SIM"` **e** o login do usuário estar listado na régua `_USU_CRED_VTEX` — só então a
   rotina oferece gerar Gift Card VTEX para os créditos selecionados que ainda não têm gift card
   (`GiftCardVtex`), perguntando confirmação apenas se algum crédito selecionado não for
   originalmente VTEX (`libera_credito.prg:250-263`). Quando confirmado, a filial de liberação é
   forçada para `"TT"` (todas as filiais) independentemente da alçada calculada anteriormente
   (`libera_credito.prg:259`, comentário "Projeto Plataforma i+5.0 - Reinaldo - 23/09/24").
7. Se a filial de liberação não foi definida pelo caminho VTEX, e o usuário tem acesso a mais de uma
   filial (ou `"TT"`), o operador digita a filial de destino manualmente, validada contra a alçada
   (`aFiliaisAlcada`) e contra a lista global de filiais (`_filiais`)
   (`libera_credito.prg:265-278`).
8. Confirmação final ("Confirma Liberacao dos Creditos?") e execução: para cada crédito marcado,
   `LiberarCredito` é chamado; se o fluxo VTEX estiver ativo e o Gift Card ainda não existir,
   `GerouGitCardVTEX` tenta criá-lo **antes** de liberar — se a criação do Gift Card falhar, aquele
   crédito específico é adicionado a `aFalhados` e **não é liberado** (`libera_credito.prg:298-320`).
   Ao final, se houve falhas: `"Houve falha na geracao de 1 ou mais vouchers na VTEX, os registros
   ainda marcados nao tiveram seu credito liberado!"` (`libera_credito.prg:328-329`).

*Fonte: `libera_credito.prg:101-343`.*

### Efetivação da liberação (`LiberarCredito`, `libera_credito.prg:770-859`)

A liberação **não altera `TCREC`** — ela apenas grava um registro em `FLIBCRED` (deletando um
registro anterior para a mesma chave, se existir, antes de reinserir — `Rec_Lock`+`DBDelete` seguido
de `DbAppend`, não um `UPDATE`) com: filial de origem do documento, empresa, dados da NF, código do
cliente, tabela, usuário que liberou (`SEN_NOME`), data/hora, filial de uso liberada
(`FILLIB`), valor absoluto do crédito, e o login Unix do operador (`USRLINUX`). Em seguida dispara
`Gera_Net_Mail_Liberacao_credito()` (e-mail de notificação, ver abaixo) e a função retorna sucesso
assim que encontra o primeiro título elegível para aquela chave (`Exit` após a primeira ocorrência —
**[INFERÊNCIA]**: assume implicitamente uma única parcela de crédito por NF/série, já que o loop para
no primeiro match).

*Fonte: `libera_credito.prg:770-859`.*

### Notificação por e-mail da liberação (`Gera_Net_Mail_Liberacao_credito`, `ganlib4.prg:68595-68737`)

- Kill-switch: só envia e-mail se a régua `_ENVNETLIBCRED` contiver `"S"` (`ganlib4.prg:68598`).
- O grupo de destinatários é resolvido dinamicamente por régua nomeada por convenção
  `"_NETMAIL" + FLIBCRED->TABELA` (ex.: régua `_NETMAILG6` para a tabela `"G6"`)
  (`ganlib4.prg:68606`) — o código contém um bloco `Do Case` inteiro (mais de 80 `Case`, um por
  loja/tabela) **comentado/morto**, substituído por essa resolução dinâmica via régua
  (`ganlib4.prg:68609-68705`); mantido apenas como referência histórica do mapeamento
  tabela→loja física. **[comportamento suspeito preservado]**: código morto extenso deixado no
  arquivo-fonte.
- O corpo do e-mail informa NF, tipo de documento, tabela, cliente, valor, data/hora da liberação,
  filial de liberação, usuário GAN e login Unix — e adiciona a marca `"** REFATURAMENTO **"` quando
  a liberação ocorreu no contexto de refaturamento (`lRefaturamento`) (`ganlib4.prg:68714-68724`).

*Fonte: `ganlib4.prg:68595-68737`.*

### Relatório de liberações (`Libera_Credito_Relatorios`, `ganlib4.prg:68740+`)

- Controle de acesso próprio: só usuários listados na régua `_RelLibCredito` podem gerar o
  relatório; caso contrário `"Acesso negado ao usuario"` (`ganlib4.prg:68764-68767`, comentário
  "RFS37020 - Log/bloqueio Auditoria"). Este acesso é **independente** da alçada de liberação
  (`TrazAlcadaCredito`) — um usuário pode ter alçada para liberar créditos sem ter acesso ao
  relatório, e vice-versa (não verificado no trecho lido, mas nenhuma chamada cruzada foi
  encontrada).
- Filtros: faixa de data de liberação, faixa de filial, gerente específico (campo habilitado apenas
  para gerente regional/master/`lTotal`, via cláusula `When`), e situação do crédito — `(N)ão
  utilizado`, `(U)tilizado` ou `(T)odos` (`ganlib4.prg:68791-68803`).
- Por padrão o relatório é restrito ao próprio usuário logado (`cGerente := SEN_NOME`), a menos que
  ele seja gerente regional, master, ou o relatório tenha sido chamado com `lTotal := .T.`
  (`ganlib4.prg:68782-68788`) — reforça que a visão consolidada de todas as liberações é
  privilégio, não padrão.

*Fonte: `ganlib4.prg:68740-68813` (trecho lido; geração completa do relatório não lida em detalhe por
estar fora do núcleo de regras de negócio — é composição de texto para impressão).

---

## Baixa de Título — Manual e Automática

### Baixa manual no caixa (`cxb_cr_Baixar`, `ganlib2.prg:43429-43494`)

Esta é a rotina central de baixa financeira **manual**, chamada a partir do fluxo de caixa (posição
corrente em `TCREC`, com variáveis de memória `pv5`..`pv9` vindas da tela de caixa representando o
valor sendo aplicado à baixa). Lógica de rateio de pagamento parcial vs. total:

- `nVlAux` = saldo em aberto do título, incluindo juros e descontos já lançados e a diferença entre
  encargo cobrado e pago: `(rval + rjur - rdesc - rvalpg) + (renc_cp - renc_pg)`
  (`ganlib2.prg:43435`).
- **Baixa total**: se o valor sendo pago (`pv5`, ou seu módulo `Abs(pv5)` no caso de devolução/
  crédito) for maior ou igual a `nVlAux`, a baixa é total — `RVALPG` recebe `rval + rjur - rdesc`
  (quitação completa) e `RENC_PG` recebe o encargo total (`renc_cp`); o troco (`pv5 - nVlAux`) é
  devolvido para a variável `pv5` do chamador, presumivelmente para aplicação em outro título/troco
  em dinheiro (`ganlib2.prg:43436-43445`).
- **Baixa parcial**: o valor pago é distribuído primeiro para cobrir o encargo pendente
  (`renc_cp - renc_pg`) e o restante para o principal (`rvalpg`); o marcador `pv9 := .t.` sinaliza ao
  chamador que houve pagamento parcial (`ganlib2.prg:43446-43454`).
- `RBAIX` só é marcado como verdadeiro (`.t.`) quando a diferença entre o valor pago total e o valor
  devido (`rval + rjur - rdesc`) é `<= 0` — ou seja, **a baixa completa é decidida por comparação de
  saldo residual, não por um flag explícito de "pagamento total" vindo da tela**
  (`ganlib2.prg:43460`, comentário no código citando a tolerância implícita de arredondamento
  `//0.01`).
- Campos gravados na baixa: `RDTPGTO` (data informada `pv6` ou hoje), `RBCO` (código do banco/meio,
  `pv7`), `RDOCBCO` (`"cx_" + número do caixa`), `RINSTR` (instrução livre `pv8`), `RUSERBX`
  (usuário do lançamento de caixa `tlojmov->juser`, ou `sen_nome` se vazio).
- **Se o título não é de serviço** (`!lServico`): o valor pago é abatido do crédito em uso do
  cliente em `SCADGER->RCREDUS` (nunca deixando ficar negativo — `IIf(rcredus - pv5x < 0, 0, ...)`),
  com o padrão de auditoria `SalvaClienteWCS("S"/"G", ...)` em torno da alteração
  (`ganlib2.prg:43468-43477`). Em seguida, é lançada a contabilização em `contab_pre(...)` — conta
  contábil de caixa ou banco (`cx_conta`/`ban->bcct`), conta de destino `112101` (para devolução/
  crédito) ou `tdebit` (demais casos), e código de histórico contábil variável conforme o meio de
  pagamento (`pv7`) (`ganlib2.prg:43481-43484`).
- **Créditos de Lista de Casamento** (`RTAB == "LC"` com `RDOCTIP` em `_notadevcredito`+
  `_SERVICOSDEV`): após a baixa, chama `atu_tsitecred(...)` para atualizar a tabela de créditos de
  devolução disponíveis ao site (`ganlib2.prg:43489-43491`) — integração com o extrato de crédito da
  LC exposto ao cliente.

*Fonte: `ganlib2.prg:43429-43494`.*

### Baixa automática por reconciliação de caixa (`lista_pend_tcrec.prg`)

Esta é uma rotina de **regularização em lote**, não um relatório passivo: ela identifica títulos
`TCREC` pendentes, tenta reconciliá-los com o lançamento de caixa correspondente (`TLOJMOV`) e, se a
reconciliação for bem-sucedida, **executa a baixa automaticamente** sem intervenção humana adicional.

**Critério de "pendente"** (`base_reprocessamento`, `lista_pend_tcrec.prg:2080-2354`): títulos
`TCREC` com `RDTEMIS` entre `hoje-30` e `hoje-2` (janela móvel de 28 dias terminando 2 dias antes de
hoje — dá tempo para o caixa fechar e contabilizar normalmente antes de considerar algo "pendente"),
`RBAIX = 0` (ainda aberto) e saldo residual diferente de zero: `RVAL - RVALPG - RDESC + RJUR <> 0`
(`lista_pend_tcrec.prg:2159-2163`, versão Oracle; idêntico em SQL/DBF). Este é o critério de negócio
de "pendência" citado no escopo — **não é "atraso" (vencimento), é "título aberto há mais de 2 dias
sem ter sido baixado pelo fluxo normal de caixa/fechamento"**, o que sugere que a rotina existe para
capturar falhas do fluxo automático normal de baixa (caixa não contabilizado, lançamento perdido),
não para cobrança de inadimplência de cliente.

**Reconciliação** (padrão repetido ~6× no arquivo para diferentes combinações Oracle/DBF e busca por
serviço vs. por NF, sempre a mesma lógica):

1. Localiza o(s) lançamento(s) de caixa (`TLOJMOV`, ou espelho `SERCON` via `ATLOJMOV`) pela chave de
   serviço (`JCHAVESERV`) ou pela chave da NF (filial+número+série).
2. Confere se o cliente do lançamento de caixa bate com o cliente do título **e** se o valor bate
   (comparação textual de string, não numérica: `alltrim(str(...)) == strtran(...)`).
   - Se cliente e valor batem: segue para validação de contabilização (próximo item).
   - Se o cliente bate mas o valor não: marca `lDivVal := .t.` (divergência de valor) e **não
     toma ação** — fica como pendência não resolvida.
   - Se o cliente não bate: marca `lDivCli := .t.` (divergência de cliente) — idem, sem ação
     automática.
3. **Validação de contabilização antes de autorizar a baixa** — cadeia de checagens, cada uma
   define `nAcao` (0 = não fazer nada / 1 = apto a agir) e a mensagem de status exibida no relatório:
   - Se o caixa daquele dia (`TLOJSDO`) ainda não foi fechado (`!lfech`): `"Caixa não foi
     fechado!"`, `nAcao := 0` — **não regulariza título de caixa em aberto**.
   - Se o caixa fechou mas o lançamento (`TLOJMOV->JLANC`) ainda não foi marcado como lançado: o
     próprio programa **corrige isso automaticamente** (`UPDATE tlojmov SET JLANC = .t.`), com
     mensagens diferenciadas conforme o motivo (`"Não houve contabilização deste dia no SAP para
     este caixa!"` se `TLOJSDO->LCTBSAP` vazio, ou `"Registro não foi processado no fechamento!"`
     caso contrário), e `nAcao := 1`.
   - Se o lançamento já está marcado `JLANC` mas ainda não tem contabilização SAP (`JCTBSAP`
     vazio): `"Não houve contabilização deste dia no SAP para este lançamento!"`, `nAcao := 1`
     (apto — presumivelmente a baixa em `TCREC` pode ocorrer independentemente do lançamento
     contábil SAP ainda não ter sido processado externamente).
   - Se já tem `JCTBSAP`, verifica em `FSAPCTB` (tabela de lançamentos contábeis SAP) se existem
     registros tipo `"DZ"` (documento de compensação/baixa) e `"ZQ"` (pagamento) para aquela
     referência:
     - Ambos presentes **e** `JCTBSAP = "2"` → `"Apto para Baixa!"`, `nAcao := 1`.
     - Só `"DZ"` presente com `JCTBSAP = "1"` → `"Não há registro ZQ desta nota na tabela
       FSAPCTB!"`, `nAcao := 1` (ainda assim marcado apto — **[INFERÊNCIA]**: aparenta
       inconsistência, pois a mensagem indica problema mas `nAcao` autoriza ação mesmo assim).
     - Nenhum dos dois → `"Não há registro DZ/ZQ desta nota na tabela FSAPCTB!"`, `nAcao := 1`
       (idem).
     - Sem nenhum registro em `FSAPCTB` para a referência → `"Não há registro de contabilização
       desta nota!"`, `nAcao := 1`.
   - Para o caso de devolução sem venda direta correspondente, a rotina ainda tenta localizar o
     número do REMITO (documento de entrada/devolução) via `ERENT` (produção ou espelho `SERCON`
     via `AERENT`); se não encontrar: `"REMITO nao encontrado!"`, `nAcao := 1`.
   - Se nenhum lançamento de caixa foi encontrado em nenhuma das tentativas (`!lAchou`): caso
     especial para valores `"0,01"` ou `"0,02"` → tratado como **"Notas GH do M1!"** (arredondamento
     de centavos do projeto "M1"/modernização de PDV) e marcado apto (`nAcao := 1`); qualquer outro
     valor sem lançamento encontrado → `"Não há lançamento desta nota no caixa!"`, `nAcao := 0`
     (fica pendente, sem ação).
4. **Execução da baixa quando `nAcao = 1`** (`lista_pend_tcrec.prg:1620-1666`): `UPDATE tcrec SET
   RDTPGTO = RDTVENC, RVALPG = RVAL, RBAIX = .T., RDT_BX = RDTVENC, RINSTR = "Mv.CX.", RUSERBX =
   <usuário do lançamento de caixa>` — a baixa automática sempre quita o título **integralmente**
   pelo valor de vencimento (`RDTVENC`) e pelo valor cheio (`RVAL`), nunca parcial, e marca a origem
   com a instrução fixa `"Mv.CX."` (Movimento de Caixa). O `WHERE` de segurança confirma novamente
   que o título ainda está em aberto e que data de vencimento, condição de pagamento e valor batem
   exatamente com o registro pendente processado, antes de aplicar o `UPDATE`
   (`lista_pend_tcrec.prg:1634`).
5. Resultado: cada registro processado cai em `aBaix` (ação tomada com sucesso) ou `aNaoB` (nenhuma
   ação complementar realizada), listados em relatório de duas abas via `Rel_pend_tcrec`
   (`lista_pend_tcrec.prg:1709-1904`, apenas apresentação/impressão).

*Fonte: `lista_pend_tcrec.prg` (arquivo inteiro; ver metodologia acima sobre a repetição de blocos).*

### Baixa automática por atraso em cartão de crédito/meio eletrônico (`sustain_agingfinc_financ.prg`)

Apesar do nome sugerir apenas extração de relatório de aging, este programa **executa baixa
automática como efeito colateral** ao gerar o relatório, para um subconjunto específico de títulos:

- Seleciona títulos `TCREC` no intervalo de datas informado interativamente pelo operador, com saldo
  residual diferente de zero e (por padrão, com a opção de considerar devolução desligada no código —
  linha `@05,02` comentada) apenas saldo positivo (`sustain_agingfinc_financ.prg:62,97-98`).
- Para cada título em aberto, cruza com `FRSAID` (a NF de saída) para obter a condição de pagamento
  (`Scpgto`) e o vendedor (`Svend`), e verifica em `TCPG_VEN` se a condição é de **cartão de
  crédito** (`VMEIOECF = 'Cartao Credito'`) **ou** está na lista fixa hardcoded de códigos
  `'00_BO_PT_ZZ_78_98_CL_TP_PX_'` (`sustain_agingfinc_financ.prg:105`) — **[INFERÊNCIA]**: essa
  lista de códigos de condição de pagamento não está documentada em comentário; presume-se cobrir
  boleto (`BO`), múltiplo (`ZZ`), PIX (`PX`) e outros meios "eletrônicos"/de recebimento
  intermediado por terceiro, onde o GAN pode legitimamente considerar o título "pago" mesmo sem
  baixa manual explícita, mas **isso não está confirmado no código**.
- **Exclusão adicional por tabela de preço**: mesmo passando no filtro de condição de pagamento,
  títulos cuja tabela (`RTAB`) esteja na lista `'62_74_76_BS_'` são excluídos da baixa automática
  (`sustain_agingfinc_financ.prg:106`) — **[INFERÊNCIA]**: provavelmente tabelas com regras
  financeiras especiais (ex.: `74` = Corporativo, já visto em `libera_credito.prg` como caso
  especial de alçada) que não devem ser baixadas por este mecanismo automático.
- Quando todas as condições batem, o título é baixado via `UPDATE tcrec SET rvalpg = RVAL, RUSERBX =
  'SISTEMA', RDT_BX = Date(), RDTPGTO = RDTEMIS, RBAIX = .T. WHERE SR_RECNO = ?`
  (`sustain_agingfinc_financ.prg:110-118`) — nota que **`RDTPGTO` é gravado com a data de emissão do
  título (`RDTEMIS`), não a data de hoje nem a data de vencimento** — diferente da baixa de
  `lista_pend_tcrec.prg`, que usa `RDTVENC`. **[comportamento suspeito preservado]**: duas rotinas de
  baixa automática distintas usam convenções diferentes de qual data gravar em `RDTPGTO`
  (`RDTVENC` vs `RDTEMIS`), o que pode gerar inconsistência em relatórios financeiros que dependem
  dessa data para calcular prazo de recebimento.
- O código também mantém, comentado, uma versão anterior da mesma baixa via `rlock()`/`Replace`
  direto no DBF (`sustain_agingfinc_financ.prg:120-126`) — evidência adicional do padrão de
  migração SQL/DBF observado em todo o sistema.
- Cada baixa automática é logada em texto simples via `logtxt(...)` na categoria
  `'rsm_ajustetcrec'` com empresa+filial+nota+tabela+valor original+valor pago
  (`sustain_agingfinc_financ.prg:128`).
- **O relatório CSV que dá nome ao programa está com a geração de linha desativada** — o bloco que
  monta `cLinha` e grava no arquivo (`FWrite`) está inteiramente comentado
  (`sustain_agingfinc_financ.prg:134-145`); apenas o cabeçalho é escrito
  (`sustain_agingfinc_financ.prg:72-83`). **[comportamento suspeito preservado]**: o programa hoje
  gera um CSV **vazio (só cabeçalho)** e o envia por e-mail (`Ger_Email`,
  `sustain_agingfinc_financ.prg:165-168`) — na prática, a função remanescente e ativa do programa é
  **apenas a baixa automática por cartão/eletrônico**, não mais a extração de aging em si. Precisa de
  validação humana: confirmar se essa desativação foi intencional (o relatório em si tornou-se
  obsoleto e só o efeito colateral de baixa é usado) ou é uma regressão não percebida.
- Interface simples de linha de comando/tela: pede data inicial/final e e-mail de destino
  (concatenado automaticamente com `"@fastshop.com.br"`), sem controle de acesso/alçada visível no
  trecho lido — qualquer operador com acesso ao programa pode disparar a baixa em lote de um período
  arbitrário.

*Fonte: `sustain_agingfinc_financ.prg` (arquivo inteiro).*

### Baixa automática de estorno via PIX (`baixaDevEstornoPix`, `ganlib6.prg:20870-20927`)

Parte do projeto "Estorno Automático via PIX" (`DMND0002137`, 27/07/2026), permite baixa **parcial
acumulativa** de um crédito de devolução (`RVAL < 0`) conforme estornos de PIX vão sendo processados:

- Localiza o título por chave de serviço (`RCHAVESERV` + `RPED`, quando disponível) ou pela chave
  completa Empresa+Filial+NF+Série+Pedido+Tabela.
- Como `RVAL`/`RVALPG` de uma devolução são negativos, o valor estornado (`nValEstornado`, recebido
  positivo) é **subtraído** de `RVALPG` para acumular no sentido negativo:
  `nNovoPago := RVALPG - nValEstornado` (ex.: `RVALPG = -1000`, estorno de `1000` →
  `nNovoPago = -2000`).
- **Baixa total** ocorre quando `nNovoPago <= RVAL` (ambos negativos — ex.: `-2000 <= -2000`);
  somente nesse caso `RBAIX`, `RDT_BX` e `RUSERBX := 'FINANC.'` são gravados. Note que
  `'FINANC.'` é o mesmo valor sentinela de `RUSERBX` já documentado em
  `data-model/07-financeiro-receber-carne.md` como "bloqueado financeiro" — aqui é reaproveitado
  para indicar baixa automática pelo processo financeiro de estorno PIX, não bloqueio.
  **[INFERÊNCIA]**: mesmo valor de campo com dois significados distintos conforme o contexto/rotina
  que o gravou, reforçando o achado já registrado no documento 01a sobre `RSTATUS`/`RUSERBX` não
  terem um vocabulário único e documentado.
- Se o estorno for apenas parcial, o título permanece em aberto com `RVALPG` atualizado, e `RDTPGTO`
  é gravado com a data de emissão do título (`rdtemis`), mesma convenção usada em
  `sustain_agingfinc_financ.prg`.
- `RINSTR` é sempre sobrescrito com o texto fixo `"Estorno Automatico"`, independentemente de baixa
  total ou parcial — **[INFERÊNCIA]**: isso apaga qualquer instrução anterior gravada no título (por
  exemplo, uma reserva de crédito feita pelo site via `"SITE CL: "+pedido`, documentada em 01a), o
  que pode ter efeito colateral em rotinas que dependam do conteúdo anterior de `RINSTR` — não
  confirmado nos arquivos analisados.

*Fonte: `ganlib6.prg:20870-20927`.*

---

## Fila de Créditos e Status Consumidos pelo Site/App (`api-credit.prg`)

Esta API (`api-credit.prg`, lido por inteiro) é a camada exposta ao site/app de vendas e ao App do
Vendedor para consultar e liberar créditos de devolução — reaproveita as mesmas funções centrais
(`RetStatusCred`, `VerificaAlcadaCredito`, `LiberarCredito`) já usadas pela tela interna
`libera_credito.prg`.

### `getCredits` — consulta de créditos disponíveis por documento (`api-credit.prg:31-346`)

- Parâmetros obrigatórios: `document` (CPF/CNPJ) e `availableOnly` (booleano). Documento é validado
  apenas por tamanho (11 ou 14 dígitos após remover máscara), sem validação de dígito verificador
  nesta API — erro genérico `"documento <X> invalido."` (`api-credit.prg:117-120`).
- Cliente é localizado por CPF/CNPJ (ordem 3 de `SCADGER`); se não encontrado: `"Nenhum cliente
  vinculado ao documento <X>"` (`api-credit.prg:128-130`).
- Percorre `TCREC` por todas as filiais configuradas na régua `_FILIAIS`, buscando pela chave
  `Empresa+Filial+Cliente` (ordem 1).
- **Bloqueio de crédito por vínculo com integração de frete (`TERRALIB`/`TERRAINHD`)**: um título é
  considerado "bloqueado" (`lBloqueada`) se `RBAIX`, ou tiver `RDT_BX`, `RUSERBX` ou `RTRANSACAO`
  preenchidos. Se bloqueado mas com `RVALPG = 0` e `RINSTR` preenchido, a API verifica se `RINSTR`
  corresponde a um registro em `TERRALIB` (do tipo diferente de `"C"` — cancelado) ou em
  `TERRAINHD`; se sim, o crédito **permanece bloqueado** (ainda em uso pela integração logística) e é
  pulado (`api-credit.prg:154-164`).
- **Auto-liberação de créditos reservados pelo site**: se o título estiver bloqueado apenas por
  `RUSERBX == "site"` (reserva feita via `creditReservation`, ver abaixo) e não estiver vinculado a
  `TERRALIB`/`TERRAINHD` ativo, a API **desfaz a reserva automaticamente**: apaga o registro
  correspondente em `BIL_CREDIT_DV`, limpa `RUSERBX`/`RINSTR` em `TCREC`, loga em
  `'apicreditliberado'+data` e trata o título como não mais bloqueado para os fins desta consulta
  (`api-credit.prg:166-181`). **[comportamento suspeito preservado]**: uma chamada de **consulta**
  (`getCredits`, semanticamente um GET) tem efeito colateral de escrita (grava/apaga registros e
  atualiza `TCREC`) — o comentário no cabeçalho do arquivo até afirma "Abre tabelas em modo read-only
  já que se trata de API do tipo GET (somente consulta, sem persistência)" (`api-credit.prg:73`),
  mas o código efetivamente persiste alterações nesse cenário.
- Filtro de elegibilidade: só entram na resposta títulos com `RVAL < 0` — **exceto** para a tabela
  `"LC"`, que adicionalmente exige `TemCondicaoLeJour(...)` (checagem de condição de "Le Jour"/prazo
  para uso do crédito de Lista de Casamento) (`api-credit.prg:191`, comentário "PPM1019").
- Campo `available` no JSON de resposta = `!lBloqueada AND status == "LIBERADO"` — ou seja, **um
  crédito só é "disponível" pela API se estiver simultaneamente liberado por alçada (`FLIBCRED`) e
  não bloqueado por nenhum dos mecanismos acima** (`api-credit.prg:218`).
- Implementação duplicada Oracle (`QueryH`) vs. DBF legado (`DbSeek`), mesmo padrão do resto do
  sistema.

*Fonte: `api-credit.prg:31-346`.*

### `releaseCredit` — liberação de crédito via API (`api-credit.prg:353-514`)

- Exige `document`, `storeId` (filial), `user` (login GAN) e `keys` (array de chaves de NF).
- Login é validado contra `GANSENHA` (`SELECT SNIVEL ... ORDER BY sdeslig, sr_recno DESC` — pega o
  registro mais recente por data de desligamento, o que sugere que usuários desligados permanecem na
  tabela e a query precisa desambiguar); se não encontrado: `"login <X> nao localizado."`
  (`api-credit.prg:441-447`).
- Filial deve existir em `SPARAMTO`, senão `"filial <X> nao encontrada."` (`api-credit.prg:454-457`).
- **Reaproveita exatamente a mesma verificação de alçada da tela interna**
  (`VerificaAlcadaCredito`) e a mesma função de efetivação (`LiberarCredito`) — ou seja, a API não
  tem uma alçada própria mais permissiva ou mais restritiva; um usuário sem alçada de tela também não
  consegue liberar via API. Se sem alçada: `"Login <X> sem alcada para liberacao na filial <Y>"`, e o
  **laço inteiro é interrompido** (`Break`) — diferente de `getCredits`, aqui uma falha de alçada em
  uma única chave aborta o processamento das chaves restantes do lote (`api-credit.prg:483-489`).

*Fonte: `api-credit.prg:353-514`.*

### `getPaymentStatusByCart` — status de crédito/voucher associado a um carrinho (`api-credit.prg:521-682`)

- Consulta um carrinho de compras (via `getShoppingCartMQ`, fora de escopo) e, para cada forma de
  pagamento do tipo "devolução" (`'DEVOLU' $ Upper(type)` — comparação por substring para tolerar
  variações de acentuação no JSON), verifica em `TCREC` se o crédito existe e não está baixado/
  usado; agrega também formas de pagamento tipo `"VOUCHER"` (Buyback, `RFS36655`).
- Retorna `allAvailable` (true somente se **todos** os créditos do carrinho estiverem disponíveis) e
  o valor total em centavos (`totalValue`).
- `validateCartPayments`/`validateCartCredits` são wrappers que chamam esta função e
  adicionalmente confirmam que cada crédito está com status `LIBERADO` **e** liberado para a filial
  específica do carrinho (`Left(aCreditData[1], 2) != cFilial` → erro) — usados como *gate* antes de
  fechar um pedido que usa crédito de devolução como forma de pagamento.

*Fonte: `api-credit.prg:521-771`.*

### `creditReservation` — reserva/desfazimento de reserva de crédito pelo site (`api-credit.prg:780-907`)

Mecanismo paralelo à liberação por alçada: permite que o **site** (não um operador humano) reserve
temporariamente um crédito durante o checkout, sem passar pela liberação gerencial.

- Ação `"reservar"`: exige que o título não esteja baixado, com `RTRANSACAO` vazio, `RVAL < 0`,
  `RTAB != "LC"` e **sem `RUSERBX` já preenchido** (não reserva um crédito já reservado/liberado por
  outra via) (`api-credit.prg:824-834`). Grava `RUSERBX := "site"` e `RINSTR := <número do pedido>`
  diretamente em `TCREC`, e insere um registro espelho em `BIL_CREDIT_DV` (pedido, chave GAN, data,
  usuário) (`api-credit.prg:838-851`).
- Ação `"desfazer"`: só permite desfazer se `RUSERBX` atual for exatamente `"site"` (não desfaz
  reserva feita por outro mecanismo) (`api-credit.prg:835-837`); apaga o registro de `BIL_CREDIT_DV`
  e limpa `RUSERBX`/`RINSTR` de volta para espaços (`api-credit.prg:862-880`).
- **Esta é a mesma convenção `RUSERBX == "site"` que `getCredits` desfaz automaticamente** quando
  detecta que não há vínculo ativo com `TERRALIB`/`TERRAINHD` — ou seja, a reserva do site é, por
  design, uma reserva "fraca": uma simples consulta de créditos disponíveis pode liberá-la de volta
  se a integração logística não a estiver segurando ativamente. **[INFERÊNCIA]**: isso sugere que a
  reserva por `creditReservation` é pensada para ser de curta duração (durante o checkout) e não
  como um bloqueio definitivo — sua persistência real depende de outro processo (a integração
  logística) assumir o controle do crédito depois.

*Fonte: `api-credit.prg:780-907`.*

### `consultaReservaDV` — consulta em lote de situação de créditos (`api-credit.prg:914-1044`)

Função de consulta pura (sem efeito colateral) que, para uma lista de chaves, classifica cada
crédito em quatro situações textuais: `"reservada"` (`RUSERBX == "site"`), `"bloqueada"` (demais
condições de `lBloqueada`), `"nao disponivel"` (`RVAL >= 0`, `RTAB == "LC"`, ou `RUSERBX` preenchido
por qualquer motivo) ou `"disponivel"` (único caso em que o valor é incluído na resposta). Nota-se
que este bloco de validação de campos obrigatórios está comentado/desativado
(`api-credit.prg:957-973`) — a função aceita o JSON sem validar a presença de `document`/
`availableOnly`, embora `document` sequer seja usado no corpo da função (apenas atribuído a uma
variável local não utilizada, `api-credit.prg:1008`) — **[comportamento suspeito preservado]**: código
morto/vestigial de uma versão anterior da função.

*Fonte: `api-credit.prg:914-1044`.*

---

## Movimentação Manual de Titularidade de Crédito (`movcredito.prg`)

Ferramenta de tela (não API) para **transferir um crédito de devolução de um cliente para outro** —
usada, segundo o comentário de cabeçalho, para "Troca de crédito para clientes" (`movcredito.prg:3`,
Luiz Panegassi, 2010). Fluxo:

1. Acesso controlado apenas pelo menu (`rotinas.xhb`), sem verificação de alçada explícita no corpo
   do programa (`movcredito.prg:29`, comentário "só será liberado no menu da IVETE inicialmente" —
   nome próprio de usuária, indicando que o acesso era originalmente restrito a uma pessoa
   específica via configuração de menu).
2. Operador digita a chave completa da NF (Empresa.Filial.Número.Série.TipoDoc) e o código do
   cliente esperado na nota.
3. **Validações antes de permitir a troca** (`movcredito.prg:79-118`):
   - Tipo de documento deve ser `DV`, `MD` ou `R2` (devolução/nota de crédito/reversão), senão
     `"O tipo de nota deve ser DV ou MD ou R2"`.
   - Título deve existir em `TCREC` (ordem 3), senão `"Documento Nao Encontrado no registro de
     contas a receber!"`.
   - Título **não pode já ter sido usado**: valida isoladamente `RUSERBX` vazio, `!RBAIX`, `RVALPG`
     vazio e `RDTPGTO` vazio — cada uma com mensagem própria (`"Nota Ja Foi Baixada! - (user)"`,
     `"(baix)"`, `"(valpg)"`, `"(dtpgto)"`), o que ajuda a diagnosticar qual campo especificamente
     impediu a troca.
   - Cliente informado deve bater com `TCREC->RCli`, senão `"Cliente informado difere do Cliente da
     Nota"`.
4. **Confirmação cruzada com o documento de entrada (`ERENT`)**: se a chave não for encontrada como
   devolução total em `ERENT`, o programa assume que pode ser uma **devolução parcial** e pede ao
   operador a nota de origem (venda), verificando sua existência em `FRSDV` (devoluções parciais);
   se não achar nenhuma correspondência: `"Nao foram encontradas devolucoes parciais para esta nota,
   por favor verifique"` (`movcredito.prg:120-155`).
5. Se a nota **foi** encontrada em `ERENT` (devolução total), verifica em `TLOJMOV` se o crédito já
   foi usado no caixa: `"Esse credito ja foi utilizado, favor verificar!"`
   (`movcredito.prg:157-161`).
6. Confirma o cliente atual do título em `SCADGER` (interrompe com `"Cliente desta nota nao
   encontrado, avise a TI"` e `Quit` — encerra o programa inteiro, não apenas o loop — se não achar,
   `movcredito.prg:166-173`), exibe os dados na tela, e pede a busca do **novo** cliente via
   `RetClienteExtrato` (rotina de busca padrão de cliente, fora de escopo).
7. **Efetivação**: `TCREC->RCLI` é sobrescrito diretamente com o código do novo cliente
   (`Rec_Lock`/`Replace`/`DbUnlock`), sem tocar em nenhum outro campo do título
   (`movcredito.prg:198-200`). Um log em texto simples é gravado (categoria
   `"mudancacredito"`) com a chave da nota, cliente antes, cliente depois e usuário
   (`movcredito.prg:202-205`).

**[INFERÊNCIA sobre risco de auditoria]**: esta rotina altera diretamente o titular de um crédito
financeiro sem qualquer aprovação por alçada (diferente de `libera_credito.prg`, que exige senha
gerencial) — o único controle é o log textual pós-fato e a restrição de acesso via menu. Vale
confirmar com o time de negócio se isso é aceitável para a reimplementação ou se deveria ganhar um
fluxo de aprovação equivalente ao de liberação de crédito.

*Fonte: `movcredito.prg` (arquivo inteiro).*

---

## Biblioteca Verificada e Descartada do Escopo (`libesbgannet.prg`)

Lido por inteiro conforme solicitado. Não contém lógica de contas a receber, baixa ou liberação de
crédito. Conteúdo real do arquivo: `CepFull` (sanitização de CEP recebido via mensagem ESB),
`reservarItems`/`Reservar` (reserva de estoque para pedidos originados do site/VTEX, incluindo lógica
de rua de separação e reserva técnica), `CriaPedItens` (cópia de itens de pedido para um novo pedido,
usado em fluxo de presente/Lista de Casamento — grava `FCARPPRESI`), `f_format_cpf_cnpj` (máscara de
CPF/CNPJ vindo do ESB), `Ambiente_Internet()` (rotina de setup de sessão/variáveis globais para
processos batch do site — réguas, caminhos de arquivo, tabela de condições de pagamento do site
`TERRAPAGTO`), `FormataTelefone` (máscara de telefone) e uma série de funções `fAPI_PATH_*` que
apenas repassam para `GetURLAPI` (tabela `api_config`) — proxies de configuração de endpoint para
APIs de serviço/garantia, não relacionadas a crédito. Nenhuma referência a `TCREC`, `FLIBCRED`,
`RCREDUS` ou `RBLOQ` foi encontrada neste arquivo.

*Fonte: `libesbgannet.prg` (arquivo inteiro, 605 linhas).*

---

## Módulo Adjacente Não Aprofundado — Concessão de Crédito a Parceiros (`DMND0002052`)

Durante o grep em `ganlib1-6.prg` foram encontradas funções de um módulo relativamente recente
(comentários de março/2026) chamado "Concessão de Crédito" (`IsCondConcessaoCredito`,
`DadosNFConcCredito`, `InformaDadosConcCredito`, `calculaJurosCC`, tabelas `CREDCONC_VENDAS`,
`CREDCONC_PARCEIROS`, `CREDCONC_PARCELAMENTOS`, `BLOQ_EXPEDICAO`). Trata-se de um mecanismo de
**financiamento direto ao cliente por um parceiro financeiro cadastrado** (não o crédito de devolução
tratado neste documento): a condição de pagamento é marcada como `VCREDCONC = 'S'` em `TCPG_VEN`
(já citado em `01a-cliente-fornecedor-credito.md`), o pedido é vinculado a um parceiro
(`CREDCONC_PARCEIROS`) com parcelamento próprio calculado por taxa de juros do parceiro
(`retornaMediaJurosCC`/`calculaJurosCC`), e a expedição do pedido fica condicionada a um status de
aprovação em `BLOQ_EXPEDICAO` (`STATUS`, `USER_LIB`, `DATA_LIB` — sugerindo alçada de aprovação
própria, não localizada nos arquivos deste levantamento). **Este módulo não foi lido em profundidade**
por estar fora dos arquivos indicados no escopo desta tarefa; citado aqui apenas como ponte para quem
for aprofundar o domínio de crédito no futuro — **[INFERÊNCIA]**: parece ser um mecanismo de crédito
completamente separado de `TCREC`/`RCREDUS`/`libera_credito.prg`, com sua própria tabela de saldo e
sua própria fila de aprovação.

*Fonte: `ganlib6.prg:19243-19607` (trecho amostral, não exaustivo).*

---

## Pontos que exigem validação humana antes de reimplementação em Java

1. **Critério único de "crédito elegível"** (`RDOCTIP` em réguas + `RVAL < 0`) está espalhado por
   pelo menos 6 funções diferentes (`libera_credito.prg`, `RetStatusCred`, `LocalizaTcrec`,
   `api-credit.prg` em 3 pontos) sempre reimplementado igual — forte candidato a virar um único
   método de domínio (`Tcrec.isCreditoElegivel()`) na reescrita, mas confirmar que todas as cópias
   são de fato idênticas em produção antes de unificar (o levantamento encontrou variações sutis de
   parênteses/precedência de `.and./.or.` entre algumas cópias que podem ou não ser equivalentes).
2. **`getCredits` (API tipo GET) tem efeito colateral de escrita** (auto-liberação de reserva
   `"site"` em `TCREC`/`BIL_CREDIT_DV`) — decidir na reescrita se isso deve continuar acoplado à
   consulta ou virar uma operação explícita separada.
3. **Duas convenções diferentes de qual data gravar em `RDTPGTO` na baixa automática**
   (`RDTVENC` em `lista_pend_tcrec.prg` vs. `RDTEMIS` em `sustain_agingfinc_financ.prg` e
   `baixaDevEstornoPix`) — confirmar com o time financeiro qual é a semântica correta antes de
   escolher uma única regra na reescrita.
4. **`sustain_agingfinc_financ.prg` hoje só executa baixa automática; a extração de aging (CSV) que
   dá nome ao programa está desativada** (bloco de geração de linha comentado) — confirmar se isso é
   intencional; se o CSV de aging ainda é necessário para SPC/Serasa ou relatório gerencial (como
   descrito no escopo original da tarefa), ele precisa ser **reconstruído**, não apenas portado, pois
   o código-fonte atual não o produz mais.
5. **`movcredito.prg` transfere titularidade de crédito financeiro sem alçada/aprovação**, diferente
   do padrão de dupla autenticação usado em `libera_credito.prg` — decidir se a reescrita deve
   equalizar o nível de controle entre as duas operações.
6. **`RUSERBX = 'FINANC.'` tem pelo menos dois significados diferentes conforme a rotina que grava**
   (bloqueio financeiro administrativo, documentado em 01a/data-model 07; e marca de baixa automática
   de estorno PIX, aqui em `baixaDevEstornoPix`) — reforça o achado do documento 01a de que os campos
   de estado/status do GAN não têm vocabulário único; a reescrita deveria separar esses conceitos em
   campos/enums distintos.
7. **Lista hardcoded de códigos de condição de pagamento** (`'00_BO_PT_ZZ_78_98_CL_TP_PX_'`) e de
   tabelas excluídas (`'62_74_76_BS_'`) em `sustain_agingfinc_financ.prg` sem comentário explicando
   o motivo de cada código — validar com o time financeiro o significado de cada um antes de
   transcrever a regra para a reescrita.
8. **Módulo de Concessão de Crédito a Parceiros (`DMND0002052`)** não foi aprofundado neste
   levantamento — se a reescrita precisar cobrir esse fluxo, será necessário um levantamento
   dedicado (arquivos de tela não identificados nesta pesquisa, apenas funções utilitárias em
   `ganlib6.prg`).
