# Notas Fiscais de Entrada (ERENT / ERECOMP / EREMAT_CP)

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do GAN (ERP Fast Shop S.A.),
> banco Oracle via SQLRDD. Complementa o levantamento de dados em
> [`data-model/02-fiscal-entrada-edi-compras.md`](../data-model/02-fiscal-entrada-edi-compras.md)
> (seções `ERENT`, `ERECOMP`, `EREMAT_CP`, linhas 1-509), lido integralmente antes desta análise. Este
> documento cobre **comportamento real**: fluxos de criação de nota de entrada (devolução de venda e
> compra), a decisão `ERECOMP` vs `EREMAT_CP`, cancelamento/estorno, o corretor de NFe rejeitadas, e
> as extrações fiscais que consomem essas tabelas.
>
> Toda regra cita `arquivo.prg:linha`. Trechos sem confirmação direta no código estão marcados
> **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.

## Metodologia e escopo efetivo

Lidos por inteiro: `api-posa.prg` (491 linhas), `atualizabasectb.prg` (141 linhas), `baixa_dv.prg`
(251 linhas), `csc_fiscal_sxef.prg` (507 linhas), `emiss_nfcompl_new.prg` (4.512 linhas, seções-chave
lidas por inteiro — cabeçalho/menu, `entrada_autom()`, `grava_array()`, `valida_dados()`),
`corretor_nfe.prg` (3.101 linhas — cabeçalho e `Corretor_NFE_Ajustes()` lidos quase por inteiro via
grep dirigido + leitura de trechos), `canc_dev.prg` (2.771 linhas — cabeçalho/validações lido por
inteiro).

`emiss_nfcompl.prg` (a versão "antiga", sem sufixo `_new`) foi verificado por grep e **não referencia
`EREMAT_CP`** — confirma que a lógica de NF complementar de ICMS com item de livro fiscal só existe na
versão `_new`, atualmente em uso.

`gan_1.prg`, `gan_2.prg`, `ganlib1.prg` e `ganlib3.prg` são arquivos gigantes (gan_1.prg tem dezenas
de milhares de linhas; `ganlib1.prg` só a função `Reg_NF_Estoq` tem ~2.900 linhas; `Cancela_NF` em
`ganlib3.prg` tem sozinha **~5.800 linhas**). Nestes casos, a metodologia foi: grep de
`FUNCTION`/`procedure` e de `erent->|erecomp->|eremat_cp->|myalert(` seguido de leitura dirigida do
corpo das funções relevantes:

- `EST7_1` (menu "Registro de Entradas", `gan_1.prg:17249`) e seus submenus `EST7_1A`
  (`gan_1.prg:17380`, chama `Reg_NF_Estoq()` — fluxo CG/AG), `EST7_1B` (`gan_1.prg:17408-18958`,
  ~1.550 linhas — fluxo DV) e `EST7_1F` (`gan_1.prg:32457-32461` — fluxo "somente livros fiscais").
- `Reg_NF_Estoq` (`ganlib1.prg:74607-77528`) — motor de entrada manual de compra/AG.
- `Reg_NF_Ent_LF` (`ganlib1.prg:234-...`) — motor de entrada "somente livros fiscais" (`EREMAT_CP`).
- `Cancela_NF` (`ganlib3.prg:10464-16259`) e `Consiste_Canc_Entrada` (`ganlib3.prg:16695-...`) —
  motor de cancelamento, lido nas validações de pré-condição; o corpo de estorno de estoque de
  `Cancela_NF` **não foi lido por inteiro** dado o tamanho (ver seção de validação humana).
- `ValidaDadosDV` e `EliminaDoCaixa_Devolucao` em `caixa_lib.prg` (45.863 linhas no total — arquivo
  não lido por inteiro, apenas as duas funções citadas, localizadas por grep de
  `function.*dv|devol|erent|estorn|revers`).
- `ext_ent_sai.prg` e `ext_ent_sai_2.prg` — grep dirigido por `eremat_cp` para confirmar o fallback
  de extração fiscal.

`extracao_robo.prg` e `extr_nf_es_filiais.prg` **não foram lidos em profundidade** nesta rodada (só
referenciados via `csc_fiscal_sxef.prg`, que hoje apenas dispara `extracao_robo.xhb` em background) —
ver seção de validação humana.

---

## 1. Visão geral: o menu "Registro de Entradas" (`EST7_1`, `gan_1.prg:17249`)

Toda entrada manual de nota fiscal no GAN passa por um único menu com 35 opções
(`gan_1.prg:17249-17364`), das quais as relevantes a este domínio são:

| Opção | Rotina | Descrição literal do menu |
|---|---|---|
| 1 | `EST7_1A` → `Reg_NF_Estoq()` | "COMPRAS DE PRODUTOS/DEV.VENDAS com N.FISCAL do CLIENTE" |
| 2 | `EST7_1B` | "DEVOLUCAO VENDAS (total) - emissao de N.F. p/ ENTRADA" |
| 3 | `EST7_1C` | "ENTRADA PRODUTO com nossa NF. retornada do CLIENTE" |
| 4 | `EST7_1D` | "CANCELAMENTO DE N.FISCAIS - mercadoria nao expedida" |
| 5 | `EST7_1E` | "OUTRAS MOV. NAO ESPECIFICADAS - EMISSAO NF. DIVERSAS" |
| 6 | `EST7_1F` → `Reg_NF_Ent_LF(.f.)` | "REGISTRAR NOTAS DE ENTRADAS SOMENTE NOS LIVROS FISCAIS" |
| 9 | `EST7_1I` | "N.F.DEVOLUCAO PARCIAL DE VENDAS - N.F. p/ ENTRADA" |

*Fonte: `gan_1.prg:17258-17266`.*

A opção 6 (`EST7_1F`, o menu que grava em `EREMAT_CP`) tem um **controle de acesso específico e
independente do restante do menu**: antes de despachar, o código testa explicitamente a opção 6 contra
uma régua de usuários autorizados:

```
if opc2 == 6 .and. myat(AllTrim(sen_nome),regua("_ACESSO_EST71F"))=0
   myalert("Usuario nao Pode Acessar Essa Rotina !!!")
```
*Fonte: `gan_1.prg:17353-17354`.* Nenhuma outra opção do menu tem esse tipo de checagem dedicada — é
um controle de acesso por lista de nomes de usuário em régua de sistema, não por perfil/papel.

---

## 2. Fluxo CG/AG — Compra (`Reg_NF_Estoq`, `ganlib1.prg:74607-77528`)

Entrada manual (`EST7_1A`) e automática/EDI compartilham a mesma função; o parâmetro `lAutom`
restringe o tipo de documento aceito:

```
if lAutom .and. C1 != "AG"
   myalert( "Para esta operacao somente e' valida a Nat. Oper. = AG" )
   loop
EndIf
```
*Fonte: `ganlib1.prg:75339-75342`.* Ou seja: **entrada automática (EDI) só aceita `TTIPDOC = "AG"`**;
`"CG"` só pode ser lançado manualmente.

### Validações de CFOP × tipo de documento

O código valida o CFOP digitado (`C2`) contra listas fixas por tipo de documento, todas via `myalert`
+ `loop` (bloqueio hard, sem exceção de usuário):

- `"CM"`/`"C9"`/`"6C"` exigem CFOP em `TNOPS` (lista de CFOPs de entrada válidos por regra fiscal
  carregada em variável de contexto) — senão "NOP invalida para este tipo de movimento..."
  (`ganlib1.prg:75353-75355`).
- `"CY"` está proibido nesta rotina: "Documento nao pode ser utilizado nesta rotina..."
  (`ganlib1.prg:75356-75358`).
- `"DF"`/`"MD"` "este documento nao movimenta estoque...(DF)" (`ganlib1.prg:75362-75364`) e `"N1"`
  "este documento nao movimenta estoque...(N1)" (`ganlib1.prg:75365-75367`) — bloqueados porque são
  documentos de livro fiscal apenas (ver seção 4).
- `"CG"` exige CFOP em `{1905, 2905}`; `"AG"` exige CFOP em `{1949, 2949}` — caso contrário
  "Operacao Triangular com NOP indevida... Fale com o Sheite!!!" (`ganlib1.prg:75383-75385`, mensagem
  literal incluindo o nome de uma pessoa — ver seção de validação humana).
- `"6C"` só pode ser lançado manualmente na filial `"14"`: "A entrada deste tipo de documento nao pode
  ser realizada na filial " + FFIR (`ganlib1.prg:75312-75315`).
- CFOP consistente com UF do transacionador: primeiro dígito `"1"` (operação interna) exige cidade do
  fornecedor na mesma UF da filial (`DUF==_chuf`); primeiro dígito `"2"` (interestadual) exige UF
  diferente — "Nat.Oper. difere da permitida p/Cidade do TRANSACIONADOR" (`ganlib1.prg:75771-75776`).
- Mês fiscal fechado: `dt < dt_lim` (data-limite calculada a partir de `SPARAMTO->pfis_mes/pfis_ano`)
  bloqueia com "este mes esta fechado para dados fiscais..." (`ganlib1.prg:75390-75392`).

### Fornecedor

Busca por CNPJ/CPF digitado (`SCADGER` ordem 3); se não encontrado: "Fornecedor nao cadastrado..."
(`ganlib1.prg:75405-75411`). Para uma cidade específica hardcoded (`rcid==1828`), exige conferência
manual da Inscrição Estadual contra o cadastro: "Preciso dos NUMEROS da Insc.Estadual" — condição
`rcid==1828` é um valor de cidade fixo no código, não parametrizado por régua
(`ganlib1.prg:75412-75419`).

### Nota fiscal duplicada

Antes de gravar, o sistema varre `ERENT` por `TFOR + TDOCEXT` (mesmo fornecedor + mesmo número de
documento) e classifica em dois níveis de severidade:

```
lxm  = ErEnt->tfor==C3 .and. !ErEnt->tcancel .and. !ErEnt->tserie==c4
If "S"$Regua("_PERMITE_NF_REPET")
   lxm1 = ErEnt->tfor==C3 .and. !ErEnt->tcancel .and. ErEnt->tnop==C2 .and. ErEnt->tserie==c4
Else
   lxm1 = ErEnt->tfor==C3 .and. !ErEnt->tcancel .and. ErEnt->tserie==c4
EndIf
```
*Fonte: `ganlib1.prg:75739-75745`.* Se `lxm1` (mesmo fornecedor, não cancelada, mesma série — e, com
a régua `_PERMITE_NF_REPET` ligada, também mesmo CFOP): bloqueio hard, "Ja'tenho este documento
lancado no sistema^ para esta empresa. Processo BARRADO!" (`ganlib1.prg:75757-75758`). Se apenas
`lxm` (mesmo fornecedor, não cancelada, série **diferente**): apenas aviso, permite prosseguir —
"Ja'tenho este documento com SERIE diferente.^ somente continue se tiver CERTEZA, ou fale c/Suporte
Tecnico de TI..." (`ganlib1.prg:75759-75760`).

---

## 3. Fluxo DV — Devolução de Venda (`EST7_1B`, `gan_1.prg:17408-18958`)

Rotina monolítica de ~1.550 linhas que cobre validação, geração da NF de entrada (`ERENT`/`ERECOMP`)
e o vínculo de volta com a nota de venda original (`FRSAID`).

### 3.1 Localização e validação da NF de venda original

A NF de venda é localizada em `FRSAID` por filial + número + série digitados. Validações, todas
bloqueantes (`myalert` + `loop`), na ordem em que aparecem no código:

1. **NF não encontrada**: `myalert(IF(L,'Nota Fiscal '+...+' nao encontrada.^est7_1b',...))`
   (`gan_1.prg:17731`).
2. **NF não é de vendas**: o CFOP (`snop`) precisa estar na lista fixa
   `"512 612 515 615 5102 5104 5112 6102 6104 5405 6404 6110 5929 6929 5922 6922 5119 6119"` —
   "Esta NFiscal nao e'de vendas..." (`gan_1.prg:17736-17738`). Há uma exceção hardcoded por CFOP
   (`"5922 6922"`) liberada apenas para usuários master ou nomes específicos
   (`"MILTONS ORLANDO TAKASHI "`) (`gan_1.prg:17734-17735`).
3. **Restrição de usuário/filial/tabela por nome hardcoded**: se o usuário não é `master` e não está
   em uma lista de nomes de pessoas concatenada com filiais (`_CDSP+"LUCIA "+_CDSP+"VALDERES "+...`),
   bloqueia: "voce nao pode fazer Devolucao nesta Filial/Tabela..." (`gan_1.prg:17739-17744`). O
   comentário no próprio código (`SR9226138`) indica que parte desses nomes hardcoded já foi retirada
   em uma limpeza anterior, mas a lista **ainda contém nomes de pessoas físicas** em vez de referenciar
   perfis/papéis (ver seção de validação humana).
4. **NF cancelada**: `elseif SCANC` → "NOTA FISCAL CANCELADA... PROCEDIMENTO INDEVIDO..."
   (`gan_1.prg:17745-17747`).
5. **NF já devolvida**: `elseif !EMPTY(SNFENTR)` → "Nota fiscal ja' devolvida pela nf: "+
   str(snfentr,6)+cMsgFilNfEntr(...) — mostra o número da NF de entrada já gerada
   (`gan_1.prg:17748-17750`). Confirma que `FRSAID.SNFENTR` é o "ponteiro" de devolução-já-feita.
6. **Prazo de 45 dias** ("art. 452", citação de artigo interno/regulamento da empresa, não
   necessariamente lei): se `date() - sdtdoc/sdtsai > 45`, bloqueia salvo usuário em lista de exceção
   (`_assadmest2+"MILTONS TAKASHI ORLANDO "+_ger+_consorcio"`), que recebe a opção adicional de
   zerar a alíquota de ICMS na devolução ("Excedeu 45d.(art.452), Considero Aliq.Icm==0 (Sim/Nao)")
   (`gan_1.prg:17766-17796`, três variações quase idênticas do mesmo bloco conforme exista romaneio).
7. **Devolução total vs parcial**: não permite devolução TOTAL se já existe devolução PARCIAL para a
   mesma NF: "Nao podemos fazer NF.Dev.TOTAL, ja' existe PARCIAL p/NF: "+str(dvnum,6)
   (`gan_1.prg:17839`, dentro do bloco de checagem — devolução parcial é tratada por rotina separada,
   opção 9/`EST7_1I` do menu, **não lida em detalhe nesta rodada**).
8. **Pedido antecipado**: bloqueia com "Indevido, NF.c/Pedido Antecipado, Lance antes no CAIXA..."
   (`gan_1.prg:17845`) — faturamento antecipado precisa ser resolvido no caixa antes da devolução.
9. **Restrições por produto/fornecedor legado** (linhas de produto descontinuadas, aparentemente nunca
   removidas do código): dias de troca restritos e hardcoded para "Compaq" (`lrest_n`),
   "Telesp"/"VIVO" (produtos com prefixo `TP`/`99TP`), "3COM" (`lrest_n2`) e "IM-IBM" (`lrest_n3`)
   (`gan_1.prg:18071-18083`) — todas marcas/fornecedores que não existem mais como tal; forte
   candidato a código morto (ver seção de validação humana).
10. **NF já tem entrada**: "Esta nota ja' tem N.Fiscal de entrada n: "+ltrim(str(snfentr))+...+'
    LAMENTO...' (`gan_1.prg:18071`, redundante com o item 5 mas em outro ponto do fluxo).

### 3.2 Emissão da nota e vínculo com FRSAID

A emissão em si delega a uma rotina comum de impressão/gravação de NF (mesmo padrão de parâmetros
posicionais `pv/pv1..pv14`/`c1..c8`/`n1..n4` documentado no cabeçalho de `emiss_nfcompl_new.prg:235-
301` como `nf_outras`) que grava `ERENT` + `ERECOMP` (corpo não relido em detalhe aqui, pois já é o
mesmo motor usado por outras emissões de NF do sistema). O ponto de negócio específico da devolução é
o vínculo de volta gravado **em `FRSAID`, não em `ERENT`**, logo após a emissão:

```
SELE FRSAID
seek str(NFIR,1)+FFIR+str(N1,6)+C1
REC_LOCK(.T.)
REPL SNFENTR WITH NXz, SMOVST WITH .F., sserie_dv with cSerieAux
GravaFilNfEntr(ffir)
```
*Fonte: `gan_1.prg:18358-18362`.* `NXz` é o número da nova NF de entrada (devolução) recém-gerada.
Isso confirma e complementa o relacionamento já mapeado na Fase 1
(`ERENT.TDOCFAT/TSERIE_FAT/TFILFAT → FRSAID`): o vínculo é **bidirecional**, com `FRSAID.SNFENTR` +
`FRSAID.SSERIE_DV` apontando de volta para o documento de entrada.

Quando a NF de venda original é tipo `VM`/`VF`/`MF` e `SNFENTR` acabou de ser preenchido, o código
também baixa automaticamente o título de crédito (`TCREC`) correspondente à venda, marcando
`RBAIX := .T.`, `RINSTR` com o texto `"NF. DV " + número`, e — se a tabela de preço for `"LC"` e o
tipo de documento estiver na régua `_notadevcredito` — atualiza o crédito disponível para o site
(`atu_tsitecred`) (`gan_1.prg:18622-18707`). Ou seja: **a simples emissão da NF de devolução já baixa
o título de venda e libera crédito ao site**, sem passar pela rotina de liberação de crédito por
alçada documentada em `07a-contas-receber-liberacao-credito.md` — são dois caminhos distintos para o
crédito ficar disponível.

### 3.3 Baixa e reversão no caixa (`caixa_lib.prg`)

Antes de um caixa poder usar uma DV como forma de pagamento/crédito, `ValidaDadosDV`
(`caixa_lib.prg:22202-...`) exige que a NF já exista em `ERENT` (ordem 2, chave
`TEMP+TFIL+TDOCEXT+TSERIE`):

```
If !ERENT->( dbSetOrder(2), dbSeek(str(nEmpDV,1)+cFilDV+str(nNFDV,9)+cSerieDV) )
   ... (verifica se é credito de cancelamento de NF de venda via TCREC, senão bloqueia)
   cMens := "NF Devolucao nao encontrada em registro de entradas !"
```
*Fonte: `caixa_lib.prg:22284-22325`.* Confirma a ordem de operações: **a nota de entrada (`ERENT`)
precisa ser criada primeiro** (fluxo da seção 3.1/3.2) antes que o caixa possa usá-la como crédito —
exceto quando se trata de um "crédito de cancelamento de NF de venda" (rastreado só por `TCREC`, sem
`ERENT` correspondente). Há também um bloqueio específico de plataforma: DV não pode ser usada se
vinculada a um Gift Card criado na VTEX ("Nao sera possivel utilizar devolucao com Voucher criado na
VTEX!", `caixa_lib.prg:22273-22279`).

A reversão de uma baixa de DV no caixa (`EliminaDoCaixa_Devolucao`, `caixa_lib.prg:31511-...`) **não
desfaz a nota de entrada** — ela apenas reabre o crédito em `TCREC` (limpa `RUSERBX`/`RTRANSACAO`,
mantendo `RBAIX = .F.` implícito) para que possa ser usado novamente
(`caixa_lib.prg:31544-31578`). O cancelamento de fato da nota de entrada é um processo totalmente
separado (seção 5).

---

## 4. `ERECOMP` vs `EREMAT_CP` — a decisão "só livro fiscal"

A Fase 1 já havia localizado o comentário-chave em `ganlib5.prg:12275`:
*"Se for entrada somente livros fiscais entao grava o item na tabela EREMAT_CP"*. A investigação desta
fase confirma que **não existe uma decisão item-a-item dentro de uma mesma nota** — a escolha entre
`ERECOMP` (movimenta estoque) e `EREMAT_CP` (só livro fiscal, sem estoque) é feita **no nível da
rotina/fluxo de entrada escolhida**, não campo a campo dentro do mesmo documento:

- **Fluxo normal** (`EST7_1A`/`Reg_NF_Estoq`, `EST7_1B`/devolução, EDI de compra): sempre grava
  `ERECOMP`.
- **Fluxo dedicado "somente livros fiscais"** (`EST7_1F` → `Reg_NF_Ent_LF`, `ganlib1.prg:234`, título
  do bloco de código *"REGISTRAR NOTAS DE ENTRADAS SOMENTE NOS LIVROS FISCAIS"*,
  `ganlib1.prg:244`): sempre grava `EREMAT_CP`, nunca `ERECOMP`.

`Reg_NF_Ent_LF` é chamada a partir de **seis pontos distintos** do sistema, todos representando
documentos que por natureza não movimentam estoque físico:

| Chamador | Contexto |
|---|---|
| `gan_1.prg:32459` | `EST7_1F`, menu manual (controle de acesso por régua, seção 1) |
| `gan_2.prg:10569` | Tipo de documento `"R0"` (retorno de armazém) |
| `gan_2.prg:12242` / `ganlib1.prg:77494` | Frete separado (`"FR"`, conhecimento de frete) |
| `gan_5d.prg:39276` / `gan_5d.prg:41921` | Conhecimento de transporte (CT-e) |
| `gera_nota.prg:1534` / `imponf.prg:1265` (via `__Reg_NF_Ent_LF`) | Importação automática de NF (XML) |
| `lib_tms.prg:1007` | Integração com TMS (Transport Management System) |

*Fontes citadas na tabela.* Ou seja: frete, conhecimento de transporte e retornos de armazém são,
por definição de negócio, tratados como "só livro fiscal" — fazem parte da escrituração fiscal
(cálculo de crédito de ICMS/PIS/COFINS sobre o frete, por exemplo) mas não geram estoque de mercadoria.

### 4.1 Cálculo de impostos dentro de `Reg_NF_Ent_LF`

Os valores fiscais são calculados e gravados diretamente nos campos de `EREMAT_CP` (não há
reaproveitamento de uma função de cálculo compartilhada com `ERECOMP` nesta rotina):

```
eremat_cp->evl_ipi  := (nBase_ipi * (nAliq_IPI /100) )
eremat_cp->evl_icms := (nBase_icm * (nAliq_ICMS/100) )
```
*Fonte: `ganlib1.prg:2355-2356`.*

```
nValorIPI   := myround( (EREMAT_CP->eqte*EREMAT_CP->EVL_UNIT) * EREMAT_CP->EALIQ_IPI/100, 2 )
nBaseCOFINS := myround( (EREMAT_CP->eqte*EREMAT_CP->EVL_UNIT) + nValorIPI + EREMAT_CP->EVL_FRETE, 2 )
```
*Fonte: `ganlib1.prg:2376,2384`.* A base de PIS/COFINS soma o valor do item + IPI + frete (sem
desconto de ICMS-ST, que é tratado separadamente). O CST de PIS/COFINS é obtido de uma função de
domínio dedicada, parametrizada pelo CFOP do item e por SUFRAMA/tipo de documento:

```
hPisCofins := RetCST_PIS_COFINS_Entradas(eremat_cp->ENOP,"" ,esuframa(erent->tfor),erent->ttipdoc,"")
```
*Fonte: `ganlib1.prg:2373,2400` (chamada duplicada em dois ramos do código — Oracle vs. legado).*

### 4.2 `entrada_autom()` — geração automática de EREMAT_CP com item fictício

`entrada_autom()` (`emiss_nfcompl_new.prg:4295-4422`), acionada pela opção 5 do menu de
`emiss_nfcompl_new.prg`, dá entrada automática de "NF Complementares de ICMS" (tipo `"CI"` na NF de
origem) importando um arquivo texto (`CHAVE`, `NF_ORIG`, `SERIE_ORIG`, ...). Após validar a NF de
origem (deve existir e ter `STIPDOC == "CI"`, senão marca `status := "I"` com motivo "TIPO DOC DA NF
COMPLEMENTAR DIFERENTE DE CI", `emiss_nfcompl_new.prg:4379-4383`), grava `ERENT` (tipo `"OE"`) via
`INSERT INTO ERENT` puro SQL (`emiss_nfcompl_new.prg:4386-4396`) e **sempre** um único item fixo em
`EREMAT_CP`:

```
csql_insert := "INSERT INTO EREMAT_CP ( EEMP, EFIL, EREMITO, EITEM, EID_MAT, EQTE, EVL_UNIT, ENOP ) "
csql_insert += "VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
Query( csql_insert, { 1, tmp->fil_dest, nRemito, 1, 40, 1, 0.01, "1409" },,,,2 )    // Confirmar
```
*Fonte: `emiss_nfcompl_new.prg:4400-4404`.* O item gravado é **fictício**: código de material fixo
`40` (provavelmente um "material genérico de complemento de ICMS" em `EGRPMAT` — não confirmado,
**[INFERÊNCIA]**), quantidade `1`, valor unitário `R$ 0,01` e CFOP fixo `"1409"` (uso interno). O
próprio comentário `// Confirmar` no código, deixado pelo autor original, sinaliza que essa gravação
não foi validada como definitiva. Os valores fiscais reais (base de ICMS, valor de ICMS, ICMS-ST)
ficam apenas no cabeçalho `ERENT` (`TMERC`, `TICM`, `TBC_ICM`, `TSUBICM`, `TSTBC_ICM` —
`emiss_nfcompl_new.prg:4465-4467` via `grava_array()`), não no item.

Duplicidade é bloqueada por `valida_dados()` (`emiss_nfcompl_new.prg:4489-4501`): busca `ERENT` por
`TEMP+TFIL+TDOCEXT+TSERIE+TFOR`; se já existe, marca `status := "I"` com motivo "NF COMPLEMENTAR JA
LANCADA" (`emiss_nfcompl_new.prg:4476-4481`). Comentários finais do arquivo resumem a regra de negócio
por completo:

```
// Nao permitir dar entrada 2x na mesma nota complementar
// Codigo de Unid. Medida = PC
// CFOP: 1409 (somente interno)
// Precisa contabilizar? Não
// Precisa do item no eremat_cp? Codigo 40
// Mastersaf
// Precisa validar a NF Original? Sim = CI + Autorizada
// Nao grava ICMS
```
*Fonte: `emiss_nfcompl_new.prg:4504-4511`.*

### 4.3 Extração fiscal: fallback `ERECOMP` → `EREMAT_CP`, e documentos sem nenhum dos dois

`ext_ent_sai.prg`/`ext_ent_sai_2.prg` (extração de movimentos entrada/saída para EFD/SPED) tratam
`ERECOMP` como fonte primária de itens e caem para `EREMAT_CP` apenas quando o documento não tem
nenhum item em `ERECOMP`:

```
elseif eremat_cp->(dbsetorder(1),dbseek(str(hRegtp:temp,1)+hRegtp:tfil+str(hRegtp:tdocint,9)))
   lEremat_cp := .t.
...
if !lErecomp .and. !lEremat_cp
   ... (documento é pulado da extração)
```
*Fonte: `ext_ent_sai.prg:398-407` (padrão repetido em `ext_ent_sai.prg:1204-1213` e em
`ext_ent_sai_2.prg`).* **Um documento de `ERENT` sem itens em nenhuma das duas tabelas é silenciosamente
omitido da extração fiscal**, sem alerta ou log de exceção visível no trecho lido — risco de nota
fiscal "invisível" para o SPED/EFD (ver seção de validação humana).

Quando o item vem de `EREMAT_CP`, o valor de ICMS não é lido de um campo armazenado — é recalculado
inline de forma simplificada, sem os refinamentos de base reduzida/ST presentes em `ERECOMP`:

```
Tmp->vr_unit  := eremat_cp->EVL_UNIT
Tmp->real_icm := eremat_cp->EALIQ_ICMS
Tmp->rec_icm  := eremat_cp->EVL_UNIT * (eremat_cp->EALIQ_ICMS/100)
```
*Fonte: `ext_ent_sai.prg:1157-1159` (e réplica em `ext_ent_sai.prg:1611-1613`).*

---

## 5. Cancelamento de Nota de Entrada (`canc_dev.prg`)

`canc_dev.prg` é um job batch (`.xhb`) dedicado a cancelamento de notas de entrada, operado por tela
de captura simples (empresa/filial/NF/série/cliente/tipo doc/remito).

### 5.1 Bloqueios de pré-condição (antes de qualquer busca em `ERENT`)

1. **Faturamento FBA (Amazon)**: bloqueio total por filial (`ExisteFilialFBA(ffir)`) — "Nao e
   permitido cancelar notas do faturamento FBA.^Todo cancelamento deve ser feito pelo portal Amazon."
   (`canc_dev.prg:192-195`) — e por nota específica (`NotaFba(ffir, n1, c1)`) — "Cancelamento
   bloqueado!^Esta e uma nota fiscal FBA (Fulfillment by Amazon).^Notas FBA nao podem ser
   canceladas.^Todo cancelamento deve ser feito pelo portal Amazon." (`canc_dev.prg:199-203`).
2. **Tipos de documento proibidos de cancelamento**: lista fixa `"XD"`, `"R2"`, `"W8"`, `"J8"`,
   `"B8"`, `"K8"`, `"O8"` — "Nao é permitido cancelar documento "+c3 (`canc_dev.prg:219-222`,
   comentário associa a `RFS36934`/"PCR Cancelamentos").
3. **Filiais WMS**: se a filial está na régua `_wmssapfil`, exige confirmação explícita porque afeta o
   WMS — "Este cancelamento afeta o WMS, gerar cancelamento fiscal ?" (`canc_dev.prg:225-231`).

### 5.2 Validação exata de identidade do documento

O documento é buscado em `ERENT` por `TEMP+TFIL+TDOCINT` e então **cada campo digitado é comparado
individualmente** contra o registro encontrado, com mensagem de erro específica por campo divergente
(`TDOCEXT`, `TSERIE`, `TFOR`, `TTIPDOC`) — nenhuma comparação composta silenciosa
(`canc_dev.prg:236-277`). Em seguida, `Consiste_Canc_Entrada` (`ganlib3.prg:16695-...`) é chamada para
as regras de negócio mais profundas.

### 5.3 `Consiste_Canc_Entrada` — regras de prazo e vínculo (`ganlib3.prg:16695-16834+`)

- **Já cancelado** → "Documento ja' cancelado..." (`ganlib3.prg:16729-16730`).
- **Mês fiscal fechado** (`tdtint < dDataLimite`, calculada de `SPARAMTO`) → "Mes fechado p/este
  documento..." (`ganlib3.prg:16731-16732`).
- **`CancNotaForaMes`**: regra adicional que bloqueia se o mês de emissão for diferente do mês atual —
  "Nota Fiscal nao pode ser cancelada (1).^Favor entrar em contato com a Area Fiscal."
  (`ganlib3.prg:16733-16734`).
- **Prazo de cancelamento de NFe junto à SEFAZ** (só se `TEMISINT` = emitida internamente, e tipo de
  documento não é `MD`/`R2`): exige que exista referência em `FR_NFE` (senão "Referencia `a NFe nao
  encontrada.^Nao sera permitido o cancelamento!"); bloqueia se a NFe foi emitida em **modo de
  contingência** ("NFe emitida a modo de contingencia.^Nao sera permitido o cancelamento!") ou está
  **"Em processamento"** pela SEFAZ ("NF esta em processamento pela SEFAZ.^Cancelamento nao
  permitido."). Se aprovada, calcula uma **janela de cancelamento em horas**:
  - Para documentos emitidos até `28/12/2011`: regra antiga fixa de **168 horas** (7 dias).
  - Para documentos mais recentes: **24 horas** por padrão (régua `_PRAZONFECANCELA`), com exceção
    por UF configurável em `_PRAZONFECANCELAEXCE` (string com trechos por UF interpretados via
    `Val(SUBSTR(...))`).
  - Excedido o prazo: "A emissao da NFe foi efetuada a mais de "+horas+"hrs.^Nao sera permitido o
    cancelamento!"
  *Fonte: `ganlib3.prg:16737-16769`.*
- **DV/devolução já lançada no caixa**: para tipos `"DV DF CY N2 MD R2"`, verifica se a NF consta em
  `TLOJMOV` (lançamento de caixa) por `NF+CLIENTE`; se sim, bloqueia: "Esta NF-Dev. esta' lancada no
  CX."+caixa+" na Filial: "+filial+" Nao posso cancelar..." (`ganlib3.prg:16771-16793`).
- **Vínculo com troca (`FTROCAS`) ainda ativa**: para `"DV DF N2 MD R2"`, se a NF de venda original
  tem um registro de troca (`FTROCAS`/`FTROCAS_ORM`) ainda não cancelado (`rcanc == 0`), bloqueia o
  cancelamento da devolução (`ganlib3.prg:16795-16834+`, lógica não totalmente lida — duas
  implementações paralelas Oracle/legado).

### 5.4 Efetivação (`canc_dev.prg:293-330`) e efeitos colaterais

Se todas as validações passam, chama o motor genérico `Cancela_NF("E", chaveDoc)`
(`ganlib3.prg:10464`, função **compartilhada entre cancelamento de saída e entrada** via parâmetro
`pES`, e com **~5.800 linhas** — não lida em profundidade nesta rodada, ver seção de validação
humana). Em caso de sucesso, `canc_dev.prg` executa efeitos colaterais adicionais:

- Se o cancelamento ocorre **no mesmo dia** da emissão (`erent->tdtint == dDtAtu`), recalcula o preço
  de reposição dos SKUs afetados (`rmRPrecoSKU`), lendo a lista de itens de `ERECOMP` para a chave do
  documento (`canc_dev.prg:300-326`) — confirma que o custo de reposição (`rcusto`/`rpreco`,
  documentado na Fase 1 em `EC_ERE`) é sensível a cancelamentos do dia.
- Notifica um sistema externo de manifesto eletrônico (`Envia_MDe_ONR(erent->TChave_Nfe)`) e cancela
  Gift Card VTEX vinculado (`CancelaGiftCardVTEX()`) (`canc_dev.prg:329-330`).
- Se a filial está na régua `_wmssapfil`, busca a carga correspondente em
  `interf04ganesb` e dispara `wms_gera_efetiva_carga("DEV", ...)` para desfazer a efetivação no WMS; se
  não encontra a nota no WMS, bloqueia com "Nao foi encontrada a Nota Fiscal para o Cancelamento no
  WIS" (`canc_dev.prg:332-343`).

---

## 6. `corretor_nfe.prg` — corretor/reprocessador de NFe de entrada rejeitadas

### 6.1 Mecanismo

`corretor_nfe.prg` é um daemon (`Main`, `corretor_nfe.prg:11-117`) que, a cada ciclo
(`Corretor_NFE_Pausa()`), varre `FR_NFE` (tabela de controle de emissão de NFe) filtrando
`status == "2"` (rejeitada pela SEFAZ) nos últimos 20 dias (`dData := date() - 20`,
`corretor_nfe.prg:79,88-89`) e copia os candidatos para uma tabela temporária
(`NFE_Copia_Registro`). O núcleo é `Corretor_NFE_Ajustes()` (`corretor_nfe.prg:136-940`): para cada
nota rejeitada, faz **casamento de padrão (string matching) sobre o texto literal da última
mensagem de rejeição da SEFAZ** (`fr_nfe->ULTIMAOBS`), aplica uma correção específica nos dados de
origem (`ERENT`/`ERECOMP` para entrada, `FRSAID`/`FRSCOMP` para saída, ou o próprio cadastro do
parceiro em `SCADGER`) e reenvia a NFe (`Envia_nfe(.f.)`).

Todo o roteamento depende de comparação de substring, case-insensitive e sem acentuação
(`SemAcento`), contra a mensagem de erro devolvida pela SEFAZ — inclusive com variações de grafia
para lidar com problemas de codificação de caracteres observados em produção (ex.:
`upper("Rejei????o")` como alternativa a `"Rejeicao"`, `corretor_nfe.prg:750`; `"informa????o"` como
alternativa a `"informacao"`, `corretor_nfe.prg:258`) — evidência de que mensagens da SEFAZ já
chegaram corrompidas/mal-decodificadas em produção e o corretor precisou de correspondências
alternativas para continuar funcionando.

### 6.2 Exemplos de correções aplicadas a `ERENT`/`ERECOMP`

| Rejeição SEFAZ (trecho da mensagem) | Correção aplicada | Fonte |
|---|---|---|
| `"Inutilizacao de numero homologado"` | Marca `fr_nfe->STATUS := "5"` (não reenviar) | `corretor_nfe.prg:189-193` |
| `"Transportador"` (só para `ENT_SAI = "E"`) | Se `erent->ttransp` vazio, preenche com o próprio fornecedor: `erent->ttransp := erent->TFOR` | `corretor_nfe.prg:194-203` |
| `"Informada IE do substituto tributario em operacao que nao e interes..."` **ou** `"CFOP de operacao interna e idDest diferente de 1"` (só para `ENT_SAI = "E"`) | Para **todos os itens** do documento em `ERECOMP`, força o primeiro dígito do CFOP para `"2"` (interestadual): `erecomp->renop := "2"+substr(erecomp->renop,2,3)` | `corretor_nfe.prg:204-221` |
| `"do elemento 'cBarra' nao "` | Sem alteração de dados — apenas reenvia (`Envia_nfe`) | `corretor_nfe.prg:226-236` |
| `"IE do destinatario nao vinculada ao CNPJ"` | Altera o **cadastro do parceiro**: `scadger->rinsc := "ISENTO"` (exceto códigos que começam com `"U"` — clientes finais/consumidor) | `corretor_nfe.prg:237-254` |
| `"NF-e sem informacao da IE do destinatario"` / `"sem tag IE do destinatario"` / variações com encoding corrompido | Altera o **cadastro do parceiro**: `scadger->rme := .t.` | `corretor_nfe.prg:256-281` |
| `"IE do substituto invalida"` / `"Informada IE do substituto tributario..."` | Nenhuma alteração de dado — apenas log (`log_errosnfe`), correção real fica comentada no código (`//Gera_Nfe_CORRETOR(...)`) | `corretor_nfe.prg:284-288` |
| `"conteudo do elemento 'pag'"` | Reemite a NFe inibindo a tag de pagamento (`Gera_Nfe_CORRETOR`), só se a NF de venda não está cancelada | `corretor_nfe.prg:290-298` |

Também ajusta `erent->tcid` (cidade) quando diverge da cidade cadastrada para o fornecedor
(`corretor_nfe.prg:571-589`) e resincroniza `FNF_REF->CH_NFREF` com `ERENT->TCHAVE_NFE`
(`corretor_nfe.prg:253-254`) — este último é literalmente o mecanismo de "ressincronização de
ERENT/ERECOMP" mencionado no escopo original da tarefa.

**Anti-padrão relevante**: pelo menos duas correções (`scadger->rinsc`, `scadger->rme`) **alteram
cadastro de terceiro (fornecedor/cliente) como efeito colateral do reprocessamento de uma única
nota fiscal rejeitada** — a mudança persiste para todas as notas futuras desse parceiro, não é
escopada ao documento que falhou. Não há registro de aprovação humana nem de auditoria específica
além do log genérico em `errosnfenew.dbf`/`log_errosnfe()`.

---

## 7. API POSA — entrada simplificada de mercadorias (`api-posa.prg`)

`api-posa.prg` expõe duas funções relacionadas a cartões-presente (POSA/INCOMM): `posaOperation()`
(consulta/ativação/desativação de cartão via fila MQ, grava em `FRSERV`/`FRSERV_TMP` — fora do
escopo desta tabela) e `geraNfAntecipado()` (`api-posa.prg:277-491`), disparada quando
`operation == "F"` — emissão de entrada antecipada de "Pins" (créditos pré-pagos).

`geraNfAntecipado()` grava `ERENT` diretamente por `add_rec`/`REPL` (não via `Query` parametrizada
como o resto do arquivo) com **valores fixos hardcoded**: `ERENT->tccust := 10000`,
`ERENT->tcpgto := "00"`, `ERENT->tnop := "1409"` (`api-posa.prg:412-442`), e itens em `ERECOMP` lidos
de uma consulta a `jcompp` (pedido de compra) — sem qualquer gravação em `EREMAT_CP` (item sempre
movimenta estoque nesta rotina). **Não há checagem de duplicidade** (nenhum `DbSeek`/`Query` de
`ERENT` existente antes do `add_rec`) — diferente de todos os outros fluxos de entrada documentados
acima, que sempre verificam NF já lançada antes de gravar.

O bloco final da função está comentado (`api-posa.prg:480-488`, chamada a
`fPosa_altera_status_conciliacao` nunca executada) e a variável `hRetorno` é atribuída a partir de
`hJsonRecebe`, uma variável local **inicializada vazia e nunca preenchida** antes do uso
(`api-posa.prg:291,321`) — o bloco inteiro dentro de `If hHasKey(hRetorno[1],"orderId")...` opera
sobre um array vazio, o que sugere que `geraNfAntecipado()` está **incompleta ou não é mais
alcançada em produção pelo caminho atual** (ver seção de validação humana).

---

## 8. Contabilização (`atualizabasectb.prg`)

Job batch que alimenta `FMOVCTB` (fila de lançamento contábil para o MASTERSAF) a partir de
`FSAPCTB` (`tipo IN ("DR","KR")`, reprocessando os últimos 15 dias). Para referências de nota de
entrada (`Left(fsapctb->referencia,2) == "NE"`), monta a chave de busca em `ERENT` por posições fixas
dentro do campo `referencia`:

```
cChaveErent := SubStr(fsapctb->referencia,3,1)
cChaveErent += SubStr(fsapctb->referencia,4,2)
cChaveErent += "   " + SubStr(fsapctb->referencia,6,6)
cChaveErent += SubStr(fsapctb->referencia,12,2)
lOk := erent->(DbSeek(cChaveErent))
```
*Fonte: `atualizabasectb.prg:74-77,92`.* A conta contábil usada para nota de entrada é **a mesma**
constante hardcoded usada para nota de saída — `cCtactb := "11232002"` — comentada em ambos os
ramos como `"Conta Contabil - NF Saida (Ativo)"` mesmo no ramo de entrada
(`atualizabasectb.prg:88,99`), o que é, no mínimo, um comentário incorreto/copiado (ver seção de
validação humana).

---

## 9. Extrações fiscais e `csc_fiscal_sxef.prg`

`csc_fiscal_sxef.prg` hoje é apenas uma tela de captura de parâmetros (UF, filial, período) que grava
um registro de controle em `EXTRACAO_CONTROLE` e dispara `extracao_robo.xhb` em background
(`myRun("nohup extracao_robo.xhb &")`, `csc_fiscal_sxef.prg:36-40`). Todo o corpo antigo da rotina
(consulta direta a `FRSAID`/`FRSCOMP`/`ERENT`/`ERECOMP`/`EC_ERE` e geração do arquivo
`fiscalnfsv1.dbf`) está **comentado/morto** no arquivo (`csc_fiscal_sxef.prg:47-506`), com o
comentário explícito: *"Este relatorio foi movido para o fonte extracao_robo.prg que gera em
background"* (`csc_fiscal_sxef.prg:45`). `extracao_robo.prg` e `extr_nf_es_filiais.prg` (a lógica
viva atual) **não foram lidos em profundidade nesta rodada** — apenas grep confirmou que também usam
o padrão `ERECOMP`/`EREMAT_CP` (seção 4.3).

---

## Pontos que exigem validação humana antes de reescrever em Java

1. **Nomes de pessoas físicas hardcoded em regra de autorização** (`EST7_1B`,
   `gan_1.prg:17734,17739-17744`) — controla quem pode lançar devolução de venda em certas
   filiais/tabelas. Mesmo com a limpeza parcial já feita (comentário `SR9226138`), a lista ainda
   contém nomes de usuários específicos em vez de perfil/papel. Confirmar com o time de negócio se
   esses usuários ainda estão ativos e qual é o critério de autorização real antes de modelar como
   papel/permissão na reescrita.
2. **Restrições de prazo de troca hardcoded por marca/fornecedor descontinuado** ("Compaq", "Telesp"/
   "VIVO", "3COM", "IM-IBM" — `gan_1.prg:18071-18083`) — fortes candidatas a código morto, mas exigem
   confirmação com o time fiscal/comercial antes de remover, pois ainda podem afetar SKUs residuais
   em estoque.
3. **`entrada_autom()` grava item fictício em `EREMAT_CP`** (código de material `40`, quantidade `1`,
   valor `R$ 0,01` — `emiss_nfcompl_new.prg:4404`) com um comentário `// Confirmar` deixado pelo
   próprio autor original no código. Validar com o time fiscal se esse item fictício ainda é
   necessário/correto ou se é uma gambiarra histórica para satisfazer uma constraint de "documento
   precisa ter ao menos 1 item" — e, em caso afirmativo, decidir como representar isso de forma
   explícita na reescrita (ex.: linha de item opcional em vez de placeholder).
4. **Documentos de entrada sem nenhum item em `ERECOMP` nem em `EREMAT_CP` são omitidos
   silenciosamente da extração fiscal EFD/SPED** (`ext_ent_sai.prg:398-407,1204-1213`) — sem log de
   exceção visível no trecho lido. Isso é um risco de compliance fiscal (nota "invisível" para o
   SPED); confirmar com o time fiscal se isso é conhecido/aceito ou se há uma trava em outro ponto do
   pipeline de extração que compensa essa lacuna.
5. **`corretor_nfe.prg` corrige rejeição de NFe por casamento de texto livre da mensagem da SEFAZ**,
   incluindo variações para mensagens corrompidas por encoding — mecanismo frágil por natureza
   (qualquer mudança de texto de rejeição pela SEFAZ quebra silenciosamente a correção
   correspondente). Mais grave: **duas das correções alteram cadastro de terceiro
   (`SCADGER->rinsc`/`SCADGER->rme`) permanentemente**, como efeito colateral de uma única nota
   rejeitada, sem trilha de aprovação. Na reescrita, considerar separar "correção pontual do
   documento" de "correção de cadastro mestre" como operações distintas, cada uma com sua própria
   auditoria.
6. **`Cancela_NF` (`ganlib3.prg:10464-16259`, ~5.800 linhas) não foi lida por inteiro** — é
   compartilhada entre cancelamento de nota de saída e de entrada via parâmetro `pES`. O
   comportamento de estorno de estoque, reversão contábil e geração do evento de cancelamento de NFe
   para a SEFAZ no ramo de entrada precisa de uma leitura dedicada (fora do escopo desta rodada) antes
   de qualquer tentativa de reimplementação — é provavelmente a maior concentração de regras de
   negócio de todo o domínio de notas de entrada.
7. **`geraNfAntecipado()` em `api-posa.prg` parece código incompleto/inalcançável**: opera sobre uma
   variável (`hRetorno`/`hJsonRecebe`) nunca populada antes do uso, e grava `ERENT` sem checagem de
   duplicidade (diferente de todos os outros fluxos de entrada do sistema). Confirmar com o time se
   essa função ainda está em uso em produção (via `cOperacao == "F"`) ou se é código morto/quebrado
   que nunca foi finalizado.
8. **Comentário de conta contábil incorreto ou copiado** em `atualizabasectb.prg:88,99` — a conta
   `"11232002"` é rotulada como `"Conta Contabil - NF Saida (Ativo)"` mesmo no ramo que trata nota de
   **entrada**. Confirmar com o time contábil/MASTERSAF se a conta em si está correta (só o
   comentário está errado) ou se há de fato uma conta diferente que deveria ser usada para entrada.
9. **`extracao_robo.prg` e `extr_nf_es_filiais.prg` não foram lidos em profundidade** — são os
   sucessores vivos da extração fiscal EFD/SPED (após a desativação de `csc_fiscal_sxef.prg`) e
   merecem uma rodada de leitura dedicada antes de qualquer decisão de reescrita do módulo de
   extração fiscal.
10. **Mensagens de erro com nomes de funcionários** ("Fale com o Sheite!!!", `ganlib1.prg:75384-75385,
    75388-75389`) — não é um risco funcional, mas é um sintoma do mesmo padrão de acoplamento a
    pessoas específicas observado nos itens 1 e 2; vale mapear a extensão desse padrão antes da
    reescrita (é provável que existam dezenas de ocorrências similares em todo o `ganlib*`/`gan_*`,
    não cobertas nesta rodada focada em notas de entrada).
