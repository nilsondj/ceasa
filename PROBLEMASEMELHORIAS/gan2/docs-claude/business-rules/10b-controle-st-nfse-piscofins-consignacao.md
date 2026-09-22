# Fase 2 — Regras de Negócio: Controle de ICMS-ST, Importação de NFS-e/RPS, PIS/COFINS na Entrada e Estoque de Terceiros

> Domínio: quatro sub-temas fiscais complementares, agrupados por serem individualmente menores —
> **`STCONTROLE`** (controle de recolhimento de ICMS Substituição Tributária sobre notas de
> entrada), **`NFEIMPORTA`** (importação do arquivo de retorno de RPS/NFS-e da prefeitura),
> **`PISCOENT`** (parametrização de PIS/COFINS na entrada de mercadorias) e **`ETERCMOV`**
> (movimento de estoque de mercadoria de terceiros/consignação).
> Reconstruído por engenharia reversa do código-fonte real (`.prg`) do sistema GAN
> (xHarbour/Harbour, Oracle via SQLRDD), sem acesso a DDL original nem à documentação funcional
> oficial.
>
> **Fontes usadas:**
> 1. `docs-claude/data-model/11-integracoes-externas-rh-diversos.md` — modelo de dados já
>    levantado (Fase 1) para as quatro tabelas deste documento (seções `STCONTROLE` linhas
>    695-741, `NFEIMPORTA` linhas 744-797, `PISCOENT` linhas 800-829, `ETERCMOV` linhas 657-693).
> 2. Leitura direta do corpo das funções em `relst.prg`, `relsupplyst.prg`, `manut_rps.prg`,
>    `conf_terc.prg`, `inventerc.prg`, `canc_dev.prg`, `gan_89.prg`, `ger_ejur.prg` — lidos por
>    inteiro ou por seção relevante conforme o tamanho do arquivo.
> 3. `ganlib3.prg` (60-90 mil linhas) — não lido por inteiro; localizada por `grep` de
>    `piscoent->` e da declaração de função central de PIS/COFINS de entrada
>    (`RetCST_PIS_COFINS_Entradas`), com o corpo completo da função lido.
> 4. `docs-claude/business-rules/02d-nfse-rps-complementares.md` — já documenta o fluxo de
>    **geração/envio** de RPS/NFS-e (`rpsgera.prg`/`manut_rps.prg`); este documento cobre o fluxo
>    **inverso** (importação do retorno da prefeitura) com mais profundidade do que aquele texto,
>    sem duplicar o que já está descrito lá.
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. **[INFERÊNCIA]** marca dedução sem
> confirmação explícita no código. Mensagens de erro/alerta são citadas literalmente entre aspas.

---

## 1. STCONTROLE — Controle de recolhimento de ICMS-ST

### 1.1 Visão geral do ciclo de vida

Diferente do que a Fase 1 supôs como possível ("criado automaticamente ao gravar ERENT?"),
`STCONTROLE` **não é alimentado automaticamente quando uma nota de entrada é gravada**. A tabela
só recebe registros através de um fluxo manual, disparado a partir do relatório fiscal
`relst.prg` (função `relst()`), ou de uma importação em lote de planilha (`importa_dados()`,
também em `relst.prg`). Não há nenhuma rotina de gravação de `ERENT`/`ERECOMP` (em `ganlib1-6.prg`
ou `entrada*.prg`) que grave `STCONTROLE` no momento da entrada da nota — a tabela existe **à
parte**, como um cadastro de controle fiscal que é populado sob demanda quando o usuário do fiscal
roda o relatório de ST e confirma o recolhimento.

Resumo do ciclo:

1. **Levantamento das pendências** — `relst.prg` varre `ERENT`/`ERECOMP` (via `entlib`/`hRegtp1`
   em ambiente Oracle) filtrando notas com item sujeito a Substituição Tributária, calcula o
   ICMS-ST devido via `calc_item_icmsst()` (`ganlib4.prg:53516`) e verifica se já existe um
   registro de pagamento em `STCONTROLE` para aquela NF+produto.
2. **Marcação manual** — o resultado é exibido em um `TBrowse` onde o operador marca/desmarca
   itens como pagos (tecla ESPAÇO) e confirma com **"Confirma recolhimento do imposto para os
   itens marcados (S/N)?"** (`relst.prg:2361`).
3. **Gravação em `STCONTROLE`** — ao confirmar, para cada item marcado:
   - Se **não existir** registro em `STCONTROLE` para a chave `CNPJ+NF+DTEMISSAO+CODPROD`
     (order 1), um registro só é criado **se o item foi marcado como pago**
     (`if tmp->pago` — comentário explícito no código: *"Se nao existir o registro em
     STCONTROLE.DBF, incluo somente se o imposto foi recolhido"*, `relst.prg:2367-2370`). Ou
     seja, **não existe registro "pendente" de ST em `STCONTROLE`** para itens nunca marcados
     como pagos — a tabela só registra o que já foi pago (ou está prestes a ser). O relatório de
     pendências (`cTipoProc="N"`) é montado comparando `ERENT`/`ERECOMP` contra a ausência de
     registro pago em `STCONTROLE`, não contra um registro "pendente" explícito.
   - Se **já existir**, o registro é atualizado (`pago_st`, `dtpgto_st`, `obspgto`, `gare`) **só
     se `FLAGCTB` ainda não estiver marcado** (`If !(tmp->FLAGCTB) // se não estiver
     contabilizado`, `relst.prg:2414`) — uma vez que o valor foi contabilizado (ver seção 1.4),
     o registro fica travado contra reescrita pela tela de confirmação.
   *Fonte: `relst.prg:2359-2427`.*
4. **Geração da guia/arquivo bancário** — opcionalmente, após confirmar o pagamento, o sistema
   oferece gerar a interface bancária Bradesco (OBB) com **"Gerar interfaces no aplicativo
   bancário - OBB Bradesco [SN]"** (`relst.prg:2429-2439`), que aciona `Gare_ST()`
   (`relst.prg:6758`) — monta um arquivo de layout posicional com um campo `"Autoriza pagamento"`
   (S/N) e outros campos de guia GARE-DR/GARE-ICMS, isto é, **o próprio GAN gera a instrução de
   pagamento bancário da guia de ST**, não apenas um relatório informativo. Ao final da geração,
   `stcontrole->gare` é marcado como `.T.` (`relst.prg:6944`).
5. **Contabilização** — separadamente (menu diferente, estado "SP"), `Gera_SAP()`
   (`relst.prg:7013`) contabiliza o valor da ST via `contabiliza("GR", chave)` e só então marca
   `stcontrole->flagctb := "1"` (`relst.prg:7077`) — este é o **único ponto do código que grava
   `FLAGCTB="1"` em `STCONTROLE`** (confirmado por grep; não há nenhuma outra ocorrência de
   `stcontrole->flagctb with`/`:=` além desta). A partir daí, o registro fica protegido contra
   qualquer alteração de `pago_st`/`gare` pela tela de confirmação (regra do item 3).
   *Fonte: `relst.prg:7038-7078`.*

### 1.2 Filtros de elegibilidade para ST (o que entra no relatório)

Antes de sequer consultar `STCONTROLE`, o item da NF de entrada precisa passar pelos seguintes
filtros, todos hardcoded/parametrizados por comentário de "solicitação fiscal":

- Produto deve ter substituição tributária configurada para a UF de entrada em `FICM_EXC`
  (`esubtrib>0 .or. emarg>0`) **e** `ERECOMP->REMARG_ST = 0` (margem de ST não zerada
  manualmente no item) (`relst.prg:1566-1574`).
- CFOP resultante `"6105"` com `ICMS=0` é descartado (*"Descarto NFs do Tipo CG"*)
  (`relst.prg:1579-1581`).
- CFOPs `6401`, `6403`, `6404` são descartados **por solicitação do Fiscal**
  (`relst.prg:1583-1587`).
- Somente itens com alíquota de ICMS presente na lista `cAliq` (parâmetro de tela, tipicamente
  12% e 7%) são considerados — **"Por solicitação da area fiscal, descarto os itens com aliq.ICMS
  diferente de 12% e 7%"** (`relst.prg:1590-1595`).

Essas exclusões são regras de negócio reais (não bugs), mas são **hardcoded no relatório**, sem
tabela de parametrização — uma mudança de alíquota ou de política fiscal exige alteração de
código-fonte. Vale revalidar com o fiscal se essas exclusões continuam corretas antes de portar
para Java.

### 1.3 `relsupplyst.prg` — relatório de acompanhamento (somente leitura) e um bug suspeito

`relsupplyst.prg` é um relatório simples, somente leitura, que lista os registros de
`STCONTROLE` dentro de um período informado, com filtro **"Somente (P)agos, (N)ao Pagos ou
(A)mbos"** (`relsupplyst.prg:56`).

**Achado — possível bug em "Não Pagos":** o laço de leitura usa `STCONTROLE->(dbSetOrder(3))`
(índice por `dtpgto_st`, [INFERÊNCIA] — ordem exata não confirmada por `DbSetOrder` explícito além
do número 3) e posiciona o cursor com
`stcontrole->(DbSeek(dTos(dDataInicial),.T.))` — ou seja, busca (soft-seek) o primeiro registro
cuja **data de pagamento** seja `>= dDataInicial` (`relsupplyst.prg:108`). Registros nunca pagos
têm `dtpgto_st` vazio (que ordena antes de qualquer data real), então o soft-seek **pula
justamente os registros não pagos** antes de alcançar `dDataInicial`, e o laço percorre a partir
daí até `dtpgto_st <= dDataFinal` (`relsupplyst.prg:112`). Na prática, isso significa que o filtro
`cFiltro == "N"` (Não Pagos) **provavelmente nunca retorna nenhuma linha**, porque o próprio
posicionamento inicial do cursor já as exclui do intervalo varrido. **[INFERÊNCIA — não testado em
runtime, mas decorre diretamente da lógica de seek sobre um índice de data com valor vazio para
"não pago"]**. Vale confirmar com o usuário fiscal se esse filtro já foi percebido como
sempre-vazio, ou se há alguma outra rotina/índice que compensa isso.

### 1.4 `importa_dados()` — importação em lote sem validação por item (achado de risco)

Além do fluxo manual de marcação via `TBrowse`, existe uma segunda porta de entrada para marcar
`STCONTROLE->PAGO_ST = .T.`: a função estática `importa_dados()` (`relst.prg:6195`), acessível a
partir do menu do relatório. O fluxo é:

1. Usuário informa caminho e nome de um arquivo texto (separado por `;`), com o aviso: **"Esta
   rotina ira' importar os dados gerados em uma planilha e gravara' como PAGO na tabela de
   Controle de Apuracao da Antecipacao Tributaria."** (`relst.prg:6240`).
2. Confirmação única, genérica, para o arquivo inteiro: **"Deseja iniciar a importacao dos dados
   ?"** (`relst.prg:6242`) — não há revisão linha a linha do conteúdo antes de gravar.
3. Para cada linha do arquivo, monta a chave `"1"+FL+CODFOR+STR(NF,9)+SERIE` e, se encontrar o
   registro em `STCONTROLE` (order 2), grava diretamente:
   `pago_st := .t.`, `dtpgto_st := date()`, `obspgto := usuário+hora` (`relst.prg:6296-6300`).

**Não há nenhuma validação de valor, de número de guia GARE, nem contraposição contra o
`VRANTST` calculado** — o import apenas confia no conteúdo do arquivo fornecido pelo operador e
marca a NF inteira (por produto) como paga. O único "gate" humano é a confirmação genérica do
passo 2, sem visibilidade item a item antes da gravação; a única auditoria pós-fato é um arquivo
de log (`aLog`) com as linhas "NF alterada para PAGO" / "NF nao localizada", gerado **depois** da
gravação já ter ocorrido. Isso é uma aprovação em massa com validação fraca — candidato natural a
exigir um gate mais forte (ex.: conferência por amostragem, ou exigência de casar valor) na
reescrita em Java.

### 1.5 Formato do campo `OBSPGTO`

Confirmado por leitura direta: `OBSPGTO` é gravado como
`UPPER(PADR(ALLTRIM(SEN_NOME),10," "))+" "+TIME()` (usuário do GAN em 10 posições + espaço + hora
`HH:MM:SS`) e lido de volta com `SUBS(OBSPGTO,1,10)` (usuário) e `SUBS(OBSPGTO,12,10)` (hora)
(`relst.prg:1618`, `2402`, `3052`, `6299`, entre outros). Confirma a suspeita já registrada na
Fase 1: é um campo texto de largura fixa com sub-segmentos manipulados por posição, sem colunas
separadas — padrão legado recorrente neste sistema.

---

## 2. NFEIMPORTA — Importação do retorno de RPS/NFS-e da prefeitura

> Este documento cobre o fluxo **de retorno** (arquivo da prefeitura → `NFEIMPORTA` →
> `FNFSERV`). Para o fluxo de **geração/envio** do RPS, ver
> `docs-claude/business-rules/02d-nfse-rps-complementares.md`, seção "Grupo 2 — Arquivo texto
> direto à prefeitura".

### 2.1 Fluxo operacional (`NFEManutImporta`, `manut_rps.prg:308`)

Processo 100% manual, tela por tela — não há job automático de importação:

1. Lista arquivos `nfe*.txt`, `ret*.txt` e `*.xml` no diretório
   `/home2/prefeitura/nfe/` (produção) ou `/home2/prefeitura/teste/` (homologação/treino),
   marcando cada um como "Importado" ou "Importar " (com espaço) conforme já exista ou não uma
   linha correspondente em `NFEIMPORTA` (busca por nome de arquivo, order 3)
   (`manut_rps.prg:399-432`).
2. Usuário escolhe um arquivo da lista (`myachoice`) e confirma **"Deseja processar o arquivo
   ?"**. Se o arquivo já estava marcado "Importado", o sistema recusa com **"Arquivo ja
   importado!"** (`manut_rps.prg:446-448`) — mas isso é apenas um aviso; nada impede
   tecnicamente reprocessar um arquivo já importado se ele for renomeado/copiado.
3. Usuário escolhe manualmente a prefeitura de origem do arquivo (São Paulo, Barueri, Rio de
   Janeiro, Taboão da Serra ou Votorantim) em um menu — **o sistema não detecta automaticamente
   o layout pelo conteúdo do arquivo**; um operador que escolher a prefeitura errada faz o parser
   errado processar (ou rejeitar) o arquivo. *Fonte: `manut_rps.prg:456-458`.*
4. Para a prefeitura escolhida, roda em sequência: `NFEValidaImporta*()` (valida
   cabeçalho/rodapé/checksums) → `NFEImporta*()` (grava `NFEIMPORTA` e atualiza `FNFSERV`) →
   `NFEContabiliza()` (contabiliza as notas do lote) → em caso de falha na importação,
   `NFELimpeza()` (remove os registros de `NFEIMPORTA` daquele arquivo, permitindo reprocessar).

### 2.2 Validação de arquivo (exemplo São Paulo, `NFEValidaImportaSaoPaulo`, `manut_rps.prg:521`)

Cada prefeitura tem um parser de largura fixa **totalmente próprio**, mas todos seguem o mesmo
padrão de validação:
- Linha de cabeçalho deve começar com `"1"` — senão **"Nao existe cabecalho no arquivo
  informado !"**.
- Última linha deve começar com `"9"` (rodapé) — senão **"Nao existe rodape no arquivo
  informado !"**.
- Quantidade de linhas de detalhe (tipo `"2"`, e não-canceladas — `SubStr(cLinha,419,1)<>"C"` para
  São Paulo) deve bater com o valor informado no rodapé — senão **"Quantidade de linhas detalhe
  diferente do informado no rodape !"**.
- Somatórios de valor de serviço, dedução, ISS e crédito (calculados linha a linha, arredondados
  via `myround(...,2)`) devem bater com os totais informados no rodapé — senão mensagens
  **"Valor da soma dos [servicos|deducoes|ISS|creditos] no detalhe diferente do informado no
  rodape !"**.
- Arquivo vazio → **"Arquivo informado esta vazio ou corrompido!"**; arquivo ilegível →
  **"Nao foi possivel abrir o arquivo informado !"**.
*Fonte: `manut_rps.prg:521-611` (São Paulo); os demais municípios (Barueri `:614-687`, RJ
`:690-766`, Taboão `:767-839`) seguem o mesmo padrão de checksums com offsets/larguras
diferentes.*

Essa validação é um bom controle de integridade estrutural do arquivo, mas **não valida o
conteúdo de negócio** (ex.: não confere se o RPS referenciado realmente pertence à Fast Shop além
da checagem de existência em `FNFSERV`, nem se o valor bate com o valor faturado internamente).

### 2.3 Gravação em `NFEIMPORTA` e atualização de `FNFSERV` (`NFEImportaSaoPaulo`, `manut_rps.prg:840`)

Para cada linha de detalhe (`left(aLinha[intCount],1) == "2"`):

1. Localiza a filial pela Inscrição Municipal do prestador (`GANEMP->GINSC_M`, sem máscara) — se
   não encontrar: **"Inscricao Municipal do Prestador nao encontrada! Favor verificar arquivo de
   retorno."** e aborta a importação inteira (`lReturn := .f.; exit`) — ou seja, **um único RPS
   com inscrição municipal não cadastrada interrompe o processamento de todo o restante do
   arquivo** (`manut_rps.prg:856-862`).
2. Grava um registro novo em `NFEIMPORTA` com todos os ~50 campos do layout posicional
   (`manut_rps.prg:869-1104`) — dados do prestador, tomador, valores de serviço/dedução/ISS,
   situação da nota etc.
3. Localiza o RPS de origem em `FNFSERV` pela chave `STR(NFIR,1)+NFILIAL+STR(NNUMRPS,6)+
   NSERIERPS` (order 1 implícito via `seek`). Se não encontrar: **"RPS [chave] do Tomador nao
   encontrado! Favor verificar arquivo de retorno."**, aborta a importação inteira
   (`manut_rps.prg:1109-1116`).
4. **Confirmado por leitura direta** (Fase 1 havia marcado isso como inferência/suspeita): o campo
   `NNFE` é reaproveitado tanto para o número da NFS-e válida quanto, via seu próprio valor, para
   o número gravado em `FNFSERV->FNFE_CANC` quando a nota está cancelada:
   ```
   If nfeimporta->nsitnf=="C" // Cancelada
      If !fnfserv->fcancel
         CancNotaServ(0, fnfserv->femp, fnfserv->ffil, fnfserv->fnf, fnfserv->fserie,
                       AllTrim(fnfserv->fmotiv), .f., fnfserv->fuserc, , .t.)
      EndIf
      replace fnfe_canc with nfeimporta->nnfe
   Else
      replace fnfe with nfeimporta->nnfe
      fnfserv->fdtemisnfe := nfeimporta->ndata
   EndIf
   ```
   (`manut_rps.prg:1119-1128`). Ou seja, **o próprio arquivo de retorno pode disparar o
   cancelamento fiscal da nota de serviço automaticamente** (`CancNotaServ(...)`), sem uma tela de
   confirmação específica para esse cancelamento em particular — a única "aprovação humana" é a
   confirmação genérica de processar o arquivo, dada no passo 2.2 acima, antes de saber quais
   notas dentro dele estão canceladas. `lRetornoNFSe=.t.` (último parâmetro) sinaliza a
   `CancNotaServ` que o cancelamento **já veio confirmado pela prefeitura**, presumivelmente para
   não reenviar um pedido de cancelamento a um evento que já é, ele próprio, uma confirmação de
   cancelamento — **[INFERÊNCIA]**, o corpo de `CancNotaServ` (`ganlib2.prg:60918`) não foi lido
   neste levantamento.

### 2.4 `NFEContabiliza()` (`manut_rps.prg:2013`) — contabilização e mudança de status pós-import

Roda logo após a importação, iterando `NFEIMPORTA` filtrado pelo nome do arquivo recém-importado
(`WHERE narquivo = ?`):

- Se `FNFSERV->FFLAGCTB` está vazio **e** (`FNFE>0` ou `FNFE_CANC>0`), contabiliza a nota
  (`contabiliza("V", chave)`) (`manut_rps.prg:2033-2034`).
- Regra especial para cartão POSA (subcódigo `"K"`): contabiliza também o AVP (adiantamento)
  (`manut_rps.prg:2037-2039`, comentário *"RFS29069 - Cartao POSA - contabilizacao do AVP -
  REQ-008"*).
- Se já estava contabilizada (`FFLAGCTB="1"`) mas **agora** tem `FNFE_CANC>0` (ou seja, chegou o
  cancelamento depois da contabilização original), contabiliza de novo (`manut_rps.prg:2043-2045`)
  — presumivelmente para gerar o estorno contábil do cancelamento **[INFERÊNCIA]**.
- Se `FSTATUS="4"` e a nota tem `FNFE>0` mas ainda não tem `FNFE_CANC` registrado, muda
  `FSTATUS` para `"6"` — comentário: *"Retorna o STatus do para enviar o cancelamento a
  prefeitura"* (`manut_rps.prg:2048-2052`), sugerindo que o status `"6"` sinaliza para outro
  processo (fora do escopo lido) enviar um pedido de cancelamento à prefeitura.
- Em caso de falha (RPS não localizado), `NFEContabiliza` retorna `.f.`, mas **os registros de
  `NFEIMPORTA` e as atualizações de `FNFSERV` já feitas por `NFEImporta*()` não são desfeitos** —
  só a mensagem final de sucesso (**"Arquivo Processado!"**) deixa de aparecer. Não há
  transação/rollback amarrando `NFEImporta*()` + `NFEContabiliza()`.

### 2.5 `NFELimpeza()` (`manut_rps.prg:2098`)

Chamada quando `NFEImporta*()` retorna falso (import abortado por erro de negócio, ex.: RPS não
encontrado) — deleta **todos** os registros de `NFEIMPORTA` daquele nome de arquivo
(`WHERE narquivo = cArquivo`), permitindo reprocessar o arquivo do zero depois de corrigir o
cadastro. Importante: como o arquivo físico já foi renomeado para minúsculas no passo de seleção
(`myrun("mv "+cArquivo+" "+lower(cArquivo))`, `manut_rps.prg:453`), o reprocessamento usa o mesmo
arquivo (já renomeado), não uma cópia nova.

---

## 3. PISCOENT — Cascata de fallback de PIS/COFINS na entrada

### 3.1 Função central: `RetCST_PIS_COFINS_Entradas` (`ganlib3.prg:49891`)

Assinatura: `RetCST_PIS_COFINS_Entradas(cCfop, cLinhaProduto, lSuframa, cTipomov, cProd,
cChaveOrigem_MP_Bem)`.

**Pré-checagens antes de consultar `PISCOENT`** (`ganlib3.prg:49912-49937`):
- Se `cChaveOrigem_MP_Bem` não está vazio, calcula `lMPBem := pegaRedImp(chave,"P") < 0 .or.
  pegaRedImp(chave,"C") < 0` (redução de base de PIS/redução de base de COFINS negativa —
  [INFERÊNCIA] sobre o significado exato de `pegaRedImp`, função não lida neste levantamento).
- Se `cTipoMov = "RR"` (devolução — [INFERÊNCIA] baseada no padrão de siglas do sistema), verifica
  se a NF de origem do item (`FRSAID`, pela chave dos 11 primeiros caracteres de
  `cChaveOrigem_MP_Bem`) é do tipo `"RU"` (bonificação) — se for, `lNFRU := .T.`.
- **Se `lMPBem` ou `lNFRU`**: a função **nem consulta `PISCOENT`** — devolve diretamente
  `PisCst="98"`, `PisAliquota=0`, `CofinsCst="98"`, `CofinsAliquota=0` (sem crédito de PIS/COFINS,
  regra explícita para devolução de mercadoria originada de bonificação).

### 3.2 Cascata de busca em `PISCOENT` (chave order 1: `CFOP+LINHA+PROD+TIPOMOV+SUFRAMA`)

Confirmado por leitura direta do corpo da função — a cascata testa, **nesta ordem exata**, oito
combinações de curinga `"TT"` para `LINHA`/`PROD`/`TIPOMOV` (o `CFOP` e o indicador `SUFRAMA`
nunca têm fallback: se a chave não casar em nenhuma das oito combinações abaixo, cai no valor
padrão fixo). As oito combinações são, na prática, **a enumeração completa de todas as
combinações possíveis de "exato" vs. "curinga TT"** para os três campos, testadas em ordem
decrescente de especificidade (3 campos exatos → 2 exatos → 1 exato → 0 exatos):

| # | LINHA | PROD | TIPOMOV | Linha do código |
|---|---|---|---|---|
| 1 | exato | exato | exato | `ganlib3.prg:49940` |
| 2 | exato | exato | `"TT"` | `ganlib3.prg:49946` |
| 3 | exato | `"TT"` | exato | `ganlib3.prg:49952` |
| 4 | `"TT"` | exato | exato | `ganlib3.prg:49959` |
| 5 | `"TT"` | exato | `"TT"` | `ganlib3.prg:49966` |
| 6 | exato | `"TT"` | `"TT"` | `ganlib3.prg:49973` |
| 7 | `"TT"` | `"TT"` | exato | `ganlib3.prg:49979` |
| 8 | `"TT"` | `"TT"` | `"TT"` | `ganlib3.prg:49985` |
| — (default) | — | — | — | `ganlib3.prg:49991-49996` — `CSTPIS="70"`, `ALIQPIS=0`,`CSTCOFINS="70"`, `ALIQCOFINS=0` |

Ou seja: **não é simplesmente "curinga no produto primeiro" nem "curinga na linha primeiro"** —
dentro do mesmo nível de especificidade (2 campos exatos, por exemplo), a ordem testada é
LINHA+PROD exatos primeiro (#2), depois LINHA+TIPOMOV exatos (#3), depois PROD+TIPOMOV exatos
(#4); e no nível de 1 campo exato, a ordem é PROD sozinho (#5), depois LINHA sozinho (#6), depois
TIPOMOV sozinho (#7). Como cada combinação é uma busca por chave exata (`DbSeek`), não há
ambiguidade real entre os ramos — cada um casa com uma linha distinta e específica da tabela
`PISCOENT` — mas a ordem de prioridade **dentro do mesmo nível de especificidade** é uma escolha
arbitrária do desenvolvedor (não há como dois ramos do mesmo nível casarem ao mesmo tempo, então a
ordem entre eles não afeta o resultado, exceto pela leve diferença de performance/nº de seeks).
`SUFRAMA` (S/N) nunca tem fallback — precisa casar exatamente em qualquer um dos oito níveis, ou o
default fixo (CST 70/alíquota 0) é usado.

Cada casamento devolve `CSTPIS`, `ALIQPIS`, `CSTCOFINS`, `ALIQCOFINS`, e um campo concatenado
`PisCoent := AllTrim(CSTPC435)+AllTrim(CSTPC436)+AllTrim(CSTPC437)` — confirma a suspeita da Fase 1
de que esses três campos são concatenados como um único valor composto (não usados
individualmente pelo chamador).

### 3.3 Ajuste pós-cascata para filiais em Bloco K (`ganlib3.prg:50003-50013`)

Depois de resolvido o CST/alíquota (seja pela cascata, seja pelo caso `lMPBem`/`lNFRU`), se
`cTipoMov $ "RR_DV"` (devolução) **e** a filial (`ffir`) está na régua `_FIL_BLOCO_K`, há uma
reclassificação final do CST:
- `PisCst=="01"` → força para `"50"` (PIS e COFINS).
- `PisCst=="06"` → força para `"70"` (PIS e COFINS).
- `PisCst=="04"` → força para `"70"` (PIS e COFINS).

Essa é uma regra de negócio adicional, específica de Bloco K, sobreposta ao resultado da tabela
`PISCOENT` — se a tabela por acaso tiver uma regra configurada para CST 01/04/06 em devolução numa
filial Bloco K, o valor da tabela é **ignorado e substituído** por este bloco de código.

### 3.4 `PISCOENT` também é usado para devolução de venda (`DR`/`DC`), não só para entrada "pura"

Achado relevante para a Fase 1 (que já suspeitava disso ao citar `PDEVCOMPITENS->RPISCOSAI`):
confirmado por leitura direta em `ganlib3.prg:52138-52166` — quando `FRSAID->STIPDOC $ "DR/DC"`
(devolução de cliente), o CFOP de saída original (`5411`/`6411`/`6202`/`5202`) é **traduzido
manualmente** para o CFOP de entrada equivalente (`1411`/`2411`/`2202`/`1202`) via `IF/ElseIf`
hardcoded, e então `RetCST_PIS_COFINS_Entradas()` é chamado **como se fosse uma entrada real**,
sempre com `cTipomov` forçado como o literal `"TT"` (curinga, não um tipo de movimento real):
```
hPisCofins := RetCST_PIS_COFINS_Entradas( cCFOP , mat->mlinha , esuframa(frsaid->SCLI),"TT", mat->mprod )
```
Isso significa que, para devolução de cliente, a busca em `PISCOENT` já entra direto nos ramos #2
ou #6 da tabela da seção 3.2 (TIPOMOV sempre curinga) — nunca casa no ramo #1 (exato), mesmo que
exista uma linha configurada com `TIPOMOV="DR"` ou `"DC"` explícito na tabela `PISCOENT`.
**[INFERÊNCIA]** — não foi confirmado se existem linhas de `PISCOENT` com `TIPOMOV` diferente de
`"TT"` para esses CFOPs, então o impacto prático pode ser nulo, mas o comportamento do código é
esse.

Outro ponto: em `funcoesmastersaf.prg:6183`, a chamada usa `LINHA="TT"` e `PROD="TT"` diretamente
como literais (não valores reais de produto), forçando a busca sempre para os ramos #7/#8 —
outro caller que intencionalmente ignora a granularidade fina da tabela.

---

## 4. ETERCMOV — Movimento de estoque de terceiros (consignação)

### 4.1 `conf_terc.prg` — job batch de reconciliação (fonte primária da tabela)

`conf_terc.prg` é um **job standalone** (roda como `conf_terc.xhb`, protegido contra execução
concorrente por `IsRunning("conf_terc.xhb")`, `conf_terc.prg:12`), sem interface — não há nenhuma
tela de confirmação; ele varre, recalcula e regrava `ETERCMOV`/`ETERC` de forma totalmente
automática, chamado presumivelmente por agendador (`GravaJob("conf_terc")` ao final,
`conf_terc.prg:949`, mas **somente no ramo não-Oracle** — no ramo Oracle a chamada a `GravaJob`
está ausente, possível assimetria/lacuna de auditoria entre os dois ambientes).

Fluxo:

1. **Janela de reprocessamento**: calcula `dt` a partir do fechamento de período em `SPARAMTO`
   (`pfech_m`/`pfech_a`, com ajuste se `pf_est` — fechamento estendido). **Apaga** todos os
   registros de `ETERCMOV` com `vdocdt >= dt` (`conf_terc.prg:88-93`) — ou seja, o período já
   fechado nunca é tocado; só o período aberto corrente é reconstruído do zero a cada execução.
2. **Classificação de tipos de documento**: `ECADMOV` (onde `tc_ter=1`, documento envolve
   terceiros) é lida para montar duas listas de tipo de documento: `d_doc` (onde
   `TFTER="D"`) e `e_doc` (demais) (`conf_terc.prg:56-75`).
3. **Parceiros a processar**: para cada linha de `SPARAMTO` com `pdocre` não vazio (empresa/filial
   do parceiro de consignação), processa:
   - **Saídas (`FRSAID`)** com tipo de documento na lista `doc` (`d_doc`+`e_doc`), não canceladas:
     para cada item de `FRSCOMP` cujo `rsped` bate com o pedido do parâmetro e o código não começa
     com `"99"` (itens internos, excluídos), verifica (por uma checagem de deduplicação
     baseada em contagem de linhas — `nAchei`/`nIgual`) se já existe o `ETERCMOV`
     correspondente; se não, cria um novo registro.
   - **Saídas canceladas**: localiza o `ETERCMOV` correspondente e **deleta fisicamente**
     (`dele`) — reflete o cancelamento retirando o movimento.
   - **Entradas (`ERENT`/`ERECOMP`)** com `tc_ter=1`: mesma lógica — cria `ETERCMOV` para
     entradas não canceladas, deleta para entradas canceladas.
4. **Sinal do campo `VES` (Entrada/Saída do ponto de vista do terceiro) é o INVERSO de
   `ECADMOV->TFUNC`**: `ves with if(ecadmov->tfunc=="E","S","E")` (`conf_terc.prg:141`,
   repetido em vários pontos). Ou seja, se o documento **funciona como entrada** para a Fast
   Shop (`TFUNC="E"`, ex.: uma compra), o movimento correspondente em `ETERCMOV` é registrado como
   **saída (`"S"`) do estoque do terceiro** — faz sentido do ponto de vista do consignante (ele
   está "perdendo" mercadoria que a Fast Shop agora tem fisicamente), mas é uma inversão que
   precisa ficar muito clara na reescrita, porque não é intuitivo pelo nome do campo. Essa
   é exatamente a lacuna que a Fase 1 havia marcado como **[INFERÊNCIA — composição exata da
   chave order 2 não isolada]**; agora está confirmada por leitura direta do código de gravação.
5. **Passes de limpeza pós-processamento** (`conf_terc.prg:736-956`):
   - Remove duplicidades de chave em `ETERC` (mantém a primeira ocorrência por
     `remp+rfil+rtip+rcod+rfor`).
   - Remove duplicidades de `ETERCMOV` (mesma chave natural + mesma qtde/valor, `vdocdt >
     31/10/2003` e `vdoctip <> "QR"` — exceção explícita para o tipo de documento `"QR"`, sem
     comentário explicando o motivo — **[INFERÊNCIA]**).
   - Garante que toda combinação produto+parceiro presente em `ETERCMOV` tenha uma linha
     correspondente em `ETERC` (LEFT JOIN + INSERT se ausente).
   - **Recalcula do zero** `ETERC.RQTE`/`ETERC.RVAL` somando todos os `ETERCMOV` daquela chave
     (soma se `VES="E"`, subtrai caso contrário); se não sobrar nenhum movimento associado
     (`v3==0`), **deleta a linha de saldo** de `ETERC`.

Ou seja, `ETERC` é uma **tabela de saldo derivado**, sempre recalculável a partir de `ETERCMOV` —
na reescrita em Java, ela pode (e provavelmente deve) virar uma view/projeção materializada em vez
de uma tabela gravada por lógica imperativa replicada em múltiplos pontos.

### 4.2 Reversão imediata em `canc_dev.prg` (cancelamento interativo, redundante com o job batch)

Quando uma entrada é cancelada interativamente (`canc_dev.prg`, por volta da linha 2490), se o
tipo de documento tem `ECADMOV->TFTER` não vazio (documento de terceiros), o cancelamento:
1. Localiza o(s) `ETERCMOV` daquela NF/documento e **reverte o saldo em `ETERC`** (operação
   inversa da soma original: `if(ves=="E", rqte-vqte, rqte+vqte)`), depois **deleta** o(s)
   registro(s) de `ETERCMOV` (`canc_dev.prg:2564-2587`, ramo DBF; `2528-2563`, ramo Oracle/SQL).

Essa reversão acontece **na hora do cancelamento**, e depois o job batch `conf_terc.prg` faz
essencialmente a mesma coisa de forma redundante na próxima execução (dupla cobertura,
aparentemente proposital como rede de segurança).

**Achado — possível bug no ramo Oracle (`canc_dev.prg:2551-2554`):** ao atualizar `rval`, o
código mistura os dois estilos de acesso a dados:
```
cSQL += "   rqte = ? ,   "      ; AAdd( aSQL, if(hReg:ves=="E",hReg:rqte-hReg:vqte,hReg:rqte+hReg:vqte))
cSQL += "   rval = ?     "      ; AAdd( aSQL, if(etercmov->ves=="E",rval-etercmov->vval,rval+etercmov->vval))
```
A linha de `rqte` usa corretamente os campos do resultado da consulta SQL (`hReg:ves`,
`hReg:rqte`, `hReg:vqte`); a linha de `rval`, no mesmo bloco, referencia `etercmov->ves`,
`etercmov->vval` e uma variável solta `rval` (sem prefixo `hReg:`) — nomes que fariam sentido no
ramo DBF (alias física posicionada), mas que neste ramo (execução via `Query()`/hash `hReg`) não
necessariamente refletem o registro correto, já que o cursor `etercmov->` pode não estar
posicionado na linha equivalente à do `hReg` da iteração. **Recomenda-se validação humana
específica deste trecho antes de portar a lógica** — o valor (`RVAL`) do saldo de terceiros pode
estar sendo calculado incorretamente em ambiente Oracle neste fluxo de cancelamento.
*Fonte: `canc_dev.prg:2548-2555`.*

### 4.3 `inventerc.prg` — ajuste manual de inventário para "perda" (achados de anti-padrão)

Ferramenta interativa para zerar saldo de terceiros considerado divergente, movendo para uma
localização física de perda ("Rua B, Box 03"). Achados:

- **Controle de acesso por lista de usuários hardcoded**: só quem estiver na string
  `cUsuariosPerm := "_JORGE_TAKASHI_RENATOS_JOAOP_ROBSONM"` (mais a régua `_DESENV`) pode usar a
  rotina — **"acesso nao permitido"** caso contrário (`inventerc.prg:15-29`). O próprio comentário
  no código (*"SR9226138 - Retirada de Hardcode de usuarios desligados dos fontes do GAN"*)
  mostra que essa lista já foi "limpa" de usuários desligados antes, e mesmo assim continua sendo
  uma lista de nomes de usuário hardcoded em vez de um papel/permissão de sistema — deve virar
  uma role/permissão de verdade na reescrita.
- **Filial restrita por hardcode**: só processa filiais `"17"`, `"30"`, `"53"`, `"54"`
  (`inventerc.prg:58-61`), com comentário indicando que a validação é "temporária" e vale só para
  filiais desativadas — outro hardcode a substituir por parametrização.
- **Data de movimento fixa e retroativa**: `EfativaMovPerda()` grava tanto em `EMOVIMTO` quanto em
  `ETERCMOV` com uma data **fixa e hardcoded** `CtoD("31/08/2010")`
  (`inventerc.prg:212, 246`), independente de quando a rotina é efetivamente executada — comentário
  do próprio autor: *"Data retroativa em relação a filiais fechadas"*. Isso significa que
  **qualquer ajuste feito por esta ferramenta, não importa a data real, aparece nos registros como
  tendo ocorrido em 31/08/2010** — um forte candidato a distorcer qualquer relatório futuro que
  use `VDOCDT`/`MDT` para reconstituir quando um ajuste realmente aconteceu. Deve ser tratado como
  bug de auditoria/trilha, não como regra de negócio válida, na reescrita.
- **Inconsistência entre comentário e código**: o bloco de gravação de `ETERCMOV` (linha 236) tem
  o comentário `// Entrada da I6`, mas grava `etercmov->ves := "S"` (Saída) associado ao
  `vdoctip := "I6"` — enquanto `EMOVIMTO` (linha 201-224) cria efetivamente **dois** registros
  (`I6`=entrada, `mfunc="E"`; `I7`=saída, `mfunc="S"`), `ETERCMOV` só recebe **um** registro,
  rotulado com o documento de entrada (`I6`) mas com o sinal de saída (`"S"`). **[INFERÊNCIA]** —
  pode ser proposital (o saldo de terceiros só precisa refletir a saída física, já que a entrada
  "I6"/saída "I7" se cancelam mutuamente no estoque próprio e o efeito líquido em `ETERC` é
  puramente a baixa do saldo de terceiros), mas a nomenclatura do comentário versus o valor
  gravado merece confirmação humana antes de reproduzir esse comportamento em Java.

### 4.4 Lógica de valorização duplicada em `gan_89.prg` e `ger_ejur.prg`

`gan_89.prg:31982-32044` e `ger_ejur.prg:396-436` implementam, de forma **praticamente idêntica**
(mesmo filtro `VTIP="E"`, mesmo sinal `if(ves=="E",1,-1)`, mesma exclusão de produtos `"99*"` e de
fornecedores na régua `_ARMAZ_EXTERNO`), uma agregação de valor de estoque de terceiros por
produto/filial usada para apuração (jurídica em um caso, fiscal/supply no outro). É lógica de
negócio duplicada por cópia entre arquivos em vez de centralizada numa função compartilhada —
candidato natural a consolidar em uma única função de domínio na reescrita (`ValorEstoqueTerceiros`
ou similar), evitando que as duas cópias divirjam com o tempo (o comentário sobre exclusão do
fornecedor "METROPOLITAN" — *"nao soma METROPOLITAN porque esta' na rua T do estoque"* — já é um
sinal de regra de negócio explicada apenas em comentário solto, sem registro formal).

### 4.5 Tabela auxiliar não documentada na Fase 1: `ETERC_FICH`

`inventerc.prg:255-267` grava também em uma tabela `ETERC_FICH` (ficha de movimento por
documento: `VDOC`, `VEMP`, `VFIL`, `VTIP`, `VDOCDT`, `VQTE`, `VUSER`, `VCOD_ORI`, `VFOR_ORI`,
`VVAL_ORI`, `VES_ORI`) que não constava no levantamento de modelo de dados da Fase 1 para este
domínio — provavelmente um log/ficha auxiliar de auditoria por documento de ajuste, não usado em
`conf_terc.prg`/`canc_dev.prg`. Recomenda-se mapeamento formal desta tabela na Fase 1 se ela for
usada por outras rotinas fora do escopo lido aqui.

---

## Pontos que exigem validação humana antes de reescrever em Java

1. **`STCONTROLE` não tem registro de "pendente"** — a ausência de registro pago é o único sinal
   de pendência; confirmar com o fiscal que este é o comportamento desejado (e não uma lacuna) do
   novo sistema, já que não há tabela/estado explícito de "aguardando pagamento".
2. **`relsupplyst.prg` — filtro "Não Pagos" provavelmente sempre vazio** (seção 1.3). Validar em
   ambiente real antes de decidir se a regra de negócio pretendida é "nunca lista não-pagos" (e
   então a tela deveria nem oferecer essa opção) ou se é um bug a corrigir na reescrita.
3. **`importa_dados()` — importação em massa de "pago" sem validação de valor/guia** (seção 1.4).
   Decidir conscientemente se o novo sistema mantém esse nível de confiança no arquivo importado
   ou exige conferência por item/casamento de valor antes de marcar como pago.
4. **Cancelamento de NFS-e disparado automaticamente pela importação do retorno** (seção 2.3) —
   confirmar com o fiscal se a ausência de uma tela de confirmação específica para "esta nota será
   cancelada automaticamente" é aceitável no novo fluxo, dado que hoje a única aprovação é
   genérica, para o arquivo inteiro, antes de saber quais notas estão canceladas dentro dele.
5. **Falta de transação entre `NFEImporta*()` e `NFEContabiliza()`** (seção 2.4) — em caso de
   falha na contabilização, os dados já gravados em `NFEIMPORTA`/`FNFSERV` não são desfeitos.
   Decidir a semântica transacional correta para o novo sistema (tudo ou nada vs. gravação parcial
   com necessidade de reprocesso manual).
6. **Cascata de `PISCOENT` — ordem exata dentro do mesmo nível de especificidade** (seção 3.2) —
   embora não gere ambiguidade prática hoje (cada nível é uma busca por chave exata distinta),
   documentar explicitamente a ordem com o time fiscal para garantir que a reescrita a preserve
   caractere por caractere, já que pequenas variações de CFOP/produto podem expor diferenças caso
   a tabela `PISCOENT` algum dia tenha entradas ambíguas.
7. **Reclassificação de CST para filiais Bloco K sobrepõe a tabela `PISCOENT`** (seção 3.3) —
   confirmar se essa regra ainda é vigente e válida para todos os cenários, ou se é resíduo de uma
   fase de transição de Bloco K já encerrada.
8. **Possível bug de cálculo de `RVAL` no cancelamento de terceiros em ambiente Oracle**
   (seção 4.2, `canc_dev.prg:2551-2554`) — precisa de validação/teste antes de portar; o valor do
   saldo de `ETERC` pode estar incorreto nesse caminho específico.
9. **Data hardcoded `31/08/2010` em ajustes de inventário de terceiros** (seção 4.3) — decidir se
   o novo sistema deve preservar essa distorção de trilha de auditoria histórica (para
   compatibilidade com dados já gravados) ou corrigir o comportamento para novos ajustes (usar a
   data real da operação).
10. **Controle de acesso por lista de usuários hardcoded em `inventerc.prg`** (seção 4.3) — deve
    virar uma permissão/role de verdade no novo sistema; a lista atual de nomes não escala nem é
    auditável.
11. **`GravaJob("conf_terc")` ausente no ramo Oracle** (seção 4.1) — confirmar se isso é uma
    lacuna real de rastreamento de execução de job em produção Oracle, ou se o agendamento externo
    não depende dessa chamada.
12. **Tabela `ETERC_FICH`** (seção 4.5) — não estava no escopo da Fase 1; mapear formalmente antes
    de decidir se ela precisa de equivalente no novo modelo de dados.
