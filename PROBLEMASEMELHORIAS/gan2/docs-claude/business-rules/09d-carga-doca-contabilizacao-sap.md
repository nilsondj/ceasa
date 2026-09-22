# Fase 2 — Regras de Negócio: Agendamento de Carga em Doca e Contabilização Automática SAP

> Dois sub-temas de menor porte individual, documentados juntos. Modelo de dados já mapeado em
> [data-model/02-fiscal-entrada-edi-compras.md](../data-model/02-fiscal-entrada-edi-compras.md),
> seções **CARGAENTCP** (linhas ~400-445), **ECADMOVSAPI** (linhas ~1021-1080) e **FSAPCTB**
> (linhas ~1083-1145). Este documento reconstrói o **comportamento** lendo o corpo das funções:
> `cargaent()` em `gan_1.prg` (lida por inteiro, linhas 151-866), o submenu de conferência/
> fechamento/efetivação de carga dentro de `entradanf()` em `gan_2.prg` (lido em profundidade nas
> seções relativas a `cargaent`/`cargaentcp`, linhas ~9260-13270), `atualizabasectb.prg` (lido por
> inteiro), `sap_cont_auto.prg` (lido por inteiro), `libcontabil.prg` (função `AtuBaseSAP`, lida
> por inteiro, mais grep dirigido no restante do arquivo de 8488 linhas), `bi_carga_lancamentos.prg`
> (função `PegaContas`, lida em profundidade) e `rel_sup_cutoff_receitas.prg` (trecho de aplicação de
> regras `ECADMOVSAPI`, lido em profundidade). `lista_pend_tcrec.prg`, `relsap.prg`,
> `funcoesmastersaf.prg`, `cor_rel_nop.prg`, `monitora_xml_gan.prg` e `gera_arq_dia_safx.prg` foram
> inspecionados por grep dirigido para confirmar o papel de cada um como **consumidor/leitor** de
> `FSAPCTB`, não gerador.
>
> **Correção importante em relação à Fase 1:** a hipótese de que `sap_cont_auto.prg` "lê
> `ECADMOVSAPI` como fonte de regras e gera lançamentos que alimentam `FSAPCTB`" não se confirma
> lendo o código. Ver seção 2 para o mecanismo real, que é mais complexo (múltiplos caminhos
> paralelos e não totalmente integrados) do que uma "engine" única.

---

## 1. Agendamento de Carga em Doca (CARGAENTCP)

### 1.1 Duas tabelas, não uma: CARGAENT (cabeçalho) e CARGAENTCP (detalhe)

A Fase 1 documentou apenas `CARGAENTCP`, mas o código deixa claro que existe uma tabela-cabeçalho
irmã, **`CARGAENT`** (sem o sufixo `CP`), com relação 1:N para `CARGAENTCP`:

- **`CARGAENT`** (cabeçalho da carga): `carga`, `data`, `filial`, `hora`, `rg` (motorista), `placa`,
  `motorista` (nome), `transport` (transportadora), `tipo`, `usrcarga` (usuário que abriu),
  `fecha` (lógico — carga fechada), `data_fecha`, `hora_fecha`. (`gan_1.prg:713-723`,
  `gan_2.prg:9980-9982`)
- **`CARGAENTCP`** (uma linha por Nota Fiscal agendada dentro da carga): `carga`, `data`, `filial`,
  `nota`, `cnpj`, `dtemissao`, `seqnf`, `codfor`, **`efetiva`** (lógico — NF já processada/efetivada
  dentro da carga). (`gan_1.prg:737-746`, `gan_2.prg:10506`)

Ambas as tabelas compartilham a mesma chave de agendamento **`CARGA + DATA + FILIAL`** — todo
`DbSeek` de carga no código é feito com `Str(nCarga,6)+DtoS(Date())+ffir` (ordem 1 de `cargaent`,
ordem 3 de `cargaentcp`), ou seja, **o número da carga só é válido/localizável no dia corrente**
(`gan_1.prg:245`, `gan_2.prg:9339,9416`). Não há tela neste conjunto de rotinas para reabrir/consultar
uma carga de um dia passado pelo número — a consulta de cargas do dia (`gan_2.prg:9288-9305`) só
lista `cargaent->data == date()`.

### 1.2 Numeração da carga

O número da carga é obtido via `pegaid("CARGA", ffir)` (numerador central por filial). Existe um
segundo caminho, só usado quando `EntradaViaColetor()` (fluxo com coletor de dados/handheld) está
ativo: se não existe nenhuma carga hoje para a filial, tenta `ExisteSequence("CARGA", ffir)` e, se
a sequence existir, chama `ZeraSequence("CARGA", ffir)` antes de gerar o novo número — ou seja, **o
numerador de carga é zerado diariamente por filial** (comentário do código legado, hoje comentado,
mas com a mesma intenção preservada no caminho Oracle atual: `// Diariamente o nr. da carga eh
zerada.`, `gan_1.prg:406`). Se a sequence não existe e não pode ser criada, a tela bloqueia com:
*"Nao foi possivel identificar o numerador da carga!"* (`gan_1.prg:411`). (`gan_1.prg:392-418`)

### 1.3 Tela `cargaent()` — agendamento (gan_1.prg:151-866)

Fluxo por sessão de tela (`do while .t.` externo, uma iteração por número de carga digitado):

1. Operador digita o número da carga (`nCarga`), ou `0` para nova.
   - **Carga existente + confirma exclusão**: se `cargaent->fecha` (carga já fechada) → bloqueia com
     *"Carga ja' fechada, impossivel exclui-la."* (`gan_1.prg:254`). Caso contrário, se a filial está
     na lista `regua("_wmssapfil")` (filiais integradas ao WMS), pergunta se a carga deve ser enviada
     ao WMS para cancelamento antes de excluir (`wms_gera_efetiva_carga(..., .t.)`,
     `gan_1.prg:258-264`). Confirmada a exclusão, apaga o cabeçalho `cargaent` e **todos** os detalhes
     `cargaentcp` da carga do dia (via loop DBF ou `DELETE FROM cargaentcp WHERE carga=? AND
     data=? AND filial=?` no caminho Oracle) — **exclusão física, não lógica**. (`gan_1.prg:267-287`)
   - **Carga existente, não exclui, mas já fechada**: pergunta *"Carga ja fechada, deseja continuar
     (somente consulta)?"`; se sim, os campos do cabeçalho (RG, placa, motorista, transportadora,
     tipo) ficam desabilitados para edição (`when !lFechada` em todos os `GET`s,
     `gan_1.prg:292-316`).
2. Lista as NFs já agendadas na carga (`aNF`), resolvendo o nome do fornecedor via `SCADGER` e
   marcando se a carga já detectou "Crossdocking" (regra específica dos CDs Cajamar 3
   (`cCdSpCaj3()`) e "Estoque Regional" (`cFilEstReg()`) via `EhCrossDocking()`).
3. Loop de edição via `myachoice` sobre a lista de NFs. Para cada NF digitada
   (`PosicionaNFEDI` posiciona `ENTLIB` pela NF):
   - **Regra de homogeneidade de Crossdocking** (só nos CDs Cajamar 3 / Estoque Regional): a
     primeira NF da carga define se ela é ou não "Crossdocking"; NFs seguintes divergentes são
     rejeitadas com *"Nota fiscal Crossdocking, não permitida nesta carga!"` ou *"Nota fiscal não
     permitida, esta carga somente permite NF Crossdocking!"* (`gan_1.prg:665-687`).
   - **Regra de homogeneidade de número de série**: a primeira NF define se a carga é "com número de
     série" (`entlib->confnserie`) ou não; NFs seguintes divergentes são rejeitadas com *"Nesta carga
     e' permitida somente notas que possuam numero de serie dos produtos!"* ou *"...que NAO possuam
     numero de serie nos produtos!"* (`gan_1.prg:689-699`).
   - **Duplicidade**: se a mesma NF (por `cnpj+nf+dtemissao+seqnf`) já está lançada em **outra** carga
     do mesmo dia/filial, rejeita com *"Esta Nota Fiscal ja' esta' lancada na carga: <nr>"*
     (`gan_1.prg:703-708`).
   - **Filial da NF**: ao criar a carga (primeira NF), a filial da NF (`entlib->filial`) deve bater
     com a filial corrente, senão *"Nota Fiscal nao pertence a esta filial."*
     (`gan_1.prg:711,729-732`).
   - Grava o cabeçalho `cargaent` (se ainda não existe) e o detalhe `cargaentcp`, depois roda uma
     conferência de **dimensão de embalagem** (`ConfereEmbalagem()` + `fConfDimCol`) e checa se o
     produto está marcado como **"reetiquetado"** (`ProdutoEhReetiquetado`), alertando *"Carga
     depende de reetiquetagem."* quando aplicável, mas **sem bloquear** o cadastro.
     (`gan_1.prg:710-847`)
   - Remoção de item: seleciona a NF da lista e confirma *"Eliminar Fornecedor [sn]:"* — exclusão
     física do registro `cargaentcp`. (`gan_1.prg:850-863`)
4. Ao sair da lista (`opc2==0`, tecla de finalizar), se `EntradaViaColetor()` está ativo, opcionalmente
   gera pedidos de coleta (`GeraPedidosColetor`), imprime etiquetas de EAN e de Ficha Técnica, e — se
   a filial está em `_WMSSAPFIL` — pergunta *"Esta carga sera' enviada para o WMS <s/n> ?"*, chamando
   `wms_gera_efetiva_carga('FOR', ...)` em caso positivo (é este o ponto em que a carga é
   efetivamente comunicada ao WMS). Se a resposta é "não", oferece excluir a carga inteira.
   (`gan_1.prg:448-647`)

**Achado central**: `cargaent()` **nunca cria registro em `ERENT`** — não há nenhum `erent->(
dbappend())` em todo o corpo da função. A função é puramente de **agendamento/triagem** (associar
NFs a uma carga/caminhão, validar homogeneidade e imprimir etiquetas). A hipótese da Fase 1 de que
esta rotina "permite conferir mercadoria... antes de gerar o remito em ERENT" está apenas
parcialmente correta: a *conferência física* e a *geração do remito* acontecem em uma tela
**diferente e muito maior**, descrita na seção 1.4.

### 1.4 Conferência, fechamento e efetivação — submenu dentro de `entradanf()` (gan_2.prg)

`entradanf()` (`gan_2.prg:8968-13267`, ~4300 linhas) é a tela geral de "Entrada de Nota Fiscal" do
CD. Uma parte dela (não a função inteira, que trata de toda a entrada fiscal/estoque, fora do escopo
deste documento) lista as cargas do dia da filial e, para cada NF de uma carga, oferece um submenu de
5 opções (`gan_2.prg:9425-9435,8984-8988`):

1. **`IMPRIME_CARGA`** — imprime a lista de NFs da carga (`sPrint_Carga`); se a carga já está fechada,
   pergunta confirmação antes de imprimir mesmo assim. (`gan_2.prg:9445-9451`)
2. **`REGISTRA_CONTAGEM`** (contagem física dos itens) — bloqueada se a NF já foi efetivada
   (*"Nota ja' efetivada."*, `gan_2.prg:9462-9463`). Lista os itens da NF (`DETENTLIB`) com
   quantidade faturada (`qtdefat`) vs. quantidade já contada (`qtdeent`) e permite digitar a
   quantidade **efetivamente recebida** por item, validada com `nqtdent <= nqtdfat`
   (`gan_2.prg:9522`) — **não é permitido contar mais do que o faturado**, mas contar menos é
   permitido e é justamente o mecanismo de divergência (ver 1.5). Se `EntradaViaColetor()` está
   ativo, em vez de digitação manual lê um arquivo de retorno do coletor (`LerArquivoColetor`) ou, se
   a filial usa WMS, o retorno vem de `wms_retorno_carga()` — nesse caminho também trata
   separadamente **hexas/IMEI danificados** (`aDanif`) e produtos com hexa faltante (`aHexFalt`).
   (`gan_2.prg:9454-9805`)
3. **`FECHAMENTO_CARGA`** — bloqueada se já fechada (*"Carga ja Fechada !!!"*, `gan_2.prg:9991`).
   Se a filial está em `_WMSSAPFIL`, **exige retorno do WMS já registrado** em
   `INTERF03ESBGAN` antes de permitir o fechamento: *"Nao e possivel realizar o fechamento da carga
   sem o retorno do WMS!"* (`gan_2.prg:9814-9827`). Valida que **todos os itens da NF já foram
   digitados/contados** (checa `digitado`/`!ConfereEmbalagem()`); se algum item não foi contado,
   bloqueia com *"Voce nao digitou todos os itens."* (`gan_2.prg:9891-9892`). Para NFs com controle
   de número de série, permite ao operador gravar/corrigir o número de série capturado por item na
   ficha técnica (`EATEC->ANSERIE`), preservando o valor original em `NSERIE_ORI` se ainda vazio
   (histórico de auditoria simples). Ao final, grava `cargaent->fecha := .t.`,
   `cargaent->data_fecha := date()`, `cargaent->hora_fecha := time()`. **Este é o único ponto do
   código onde `FECHA` é setado como verdadeiro** — não há rotina de "reabertura" de carga fechada.
   (`gan_2.prg:9806-9993`)
4. **`EFETIVA_ENTRADA`** (Entrada Efetiva) — a rotina mais extensa e crítica:
   - Se não está em fluxo de coletor, exige confirmação de que a "Contagem Física" já foi acessada
     (*"Antes de efetivar a entrada, voce deve acessar a opcao^REGISTRAR CONTAGEM FISICA DOS
     ITENS"*). (`gan_2.prg:9999-9998`)
   - Roda novamente a conferência de dimensão de embalagem para todos os itens ainda pendentes na
     carga inteira (não só a NF corrente); se houver pendência, bloqueia com *"Nao sera possivel
     efetivar a entrada da carga ^ ate que seja executado o ajuste das divergencias
     encontradas."* (`gan_2.prg:10097-10106`).
   - Confirma *"Confirma Efetivar Entrada [s/n] ?"*, e só prossegue se a carga já está **fechada**
     (`lFecha`) — não é possível efetivar NF de carga ainda aberta. (`gan_2.prg:10111-10113`)
   - Valida que a NF ainda não foi efetivada (*"Nota fiscal ja' efetivada nesta carga !"*), que existe
     em `ENTLIB`, e que **não existe já um `ERENT` não cancelado** para o mesmo número+série+
     fornecedor: *"ATENCAO!^Ja consta lancamento de uma Nota Fiscal com^este numero e serie para o
     fornecedor: <cod>"* — bloqueio duro contra duplicidade de remito. (`gan_2.prg:10134-10348`)
   - Consulta o status da NFe na SEFAZ (`Valida_Status_NFe_OR`); se cancelada ou com erro, interrompe
     silenciosamente (`LOOP`). (`gan_2.prg:10350-10367`)
   - Classifica o **tipo de operação** (`nTipoOper`) a partir de `ENTLIB->TIPODOC` — mapeamento fixo
     de siglas de documento para operação (transferência, retorno de conserto, troca em garantia,
     bonificação/retorno de demonstração via WMS, entrada de operador logístico, FBA Amazon etc.); se
     o tipo de documento não tem mapeamento, bloqueia com *"Tipo de Movimento <TIPODOC> nao previso
     para entrada !"*. (`gan_2.prg:10179-10229`)
   - **Atalho de devolução total** (ver seção 1.5).
   - Para os itens não totalmente devolvidos, delega o processamento item a item para
     `ProcessaDETENTLIB_EntradaNF()` (`gan_2.prg:13274` em diante — função estática dedicada,
     controla reserva técnica de estoque para os itens a devolver — **fora de escopo detalhado**
     deste documento, que se concentra em `CARGAENTCP`/contabilização).
   - Ao final, marca `cargaentcp->efetiva := .t.` (`gan_2.prg:13172-13176`) e chama `RecADV(...)`
     (geração de "Recebimento ADV", DMND0001707, **[NÃO APROFUNDADO]**).
   - A geração efetiva do remito em `ERENT` **não foi localizada como `DbAppend` direto dentro desta
     função** — o rastro de código (leituras de `erent->tdocint` já preenchido logo após esta etapa,
     e chamadas a `Reg_NF_Ent_LF()`/`Reg_NF_Estoq()` em `ganlib1.prg` para os casos "Triangular")
     indica que a gravação de `ERENT` é delegada a rotinas de biblioteca (`ganlib1.prg` e
     possivelmente outras, conforme `nTipoOper`) chamadas de dentro dos ramos do `do case` de tipo de
     operação. **[NÃO APROFUNDADO — fora do escopo declarado desta tarefa; recomenda-se
     levantamento dedicado de `Reg_NF_Ent_LF`/`Reg_NF_Estoq`/demais rotinas por `nTipoOper` em
     `ganlib1.prg` se a reescrita precisar replicar a criação de `ERENT`]**.
   - Para o caso específico `ENTRADA_75_FBA` (Amazon FBA), o próprio `entradanf()` chama
     explicitamente `contabiliza("E", Str(erent->temp,1)+erent->tfil+Str(erent->tdocint,9))` logo
     após a efetivação (`gan_2.prg:13254`) — ver seção 2 para o que essa chamada realmente faz (e o
     que **não** faz).
5. **`IMPRIME_ETIQ`** — imprime etiquetas de conjuntos (todas ou de um produto específico),
   `Imprime_Etq_Conj()`. (`gan_2.prg:13194-13213`)

### 1.5 Tolerância/divergência entre esperado e recebido

Não existe um percentual de tolerância configurável. O mecanismo real é:

- Quantidade recebida (`qtdeent`) nunca pode exceder a quantidade faturada (`qtdefat`) — validação de
  tela (`gan_2.prg:9522`).
- Qualquer diferença para menos é gravada em `qtdedev` (`qtdefat - qtdeent`), e, quando **todos** os
  itens da NF têm `qtdedev+qtdedev_av == qtdefat` (ou seja, **devolução total da nota** — nada foi
  efetivamente recebido), a rotina de efetivação **não gera remito de entrada**: em vez disso, grava
  um registro por item em **`FDEVFOR`** (controle de devolução ao fornecedor, campos como
  `qtd_fat`/`qtd_ent`/`qtd_dev`/`qtd_falta`/`qtd_avaria`/`motivo`) e marca diretamente
  `cargaentcp->efetiva := .t.`, exibindo *"DEVOLUCAO TOTAL DA NOTA: Utilizar a propria nota fiscal do
  fornecedor."* — ou seja, quando a carga é recusada por completo, o sistema não cria um documento
  fiscal de entrada próprio; instrui o operador a usar a própria NF do fornecedor como comprovante da
  devolução. (`gan_2.prg:10376-10511`)
- Esse atalho de devolução total **só roda para filiais fora da lista `_WMSSAPFIL`**
  (`lDevTotal := at(ffir, regua("_WMSSAPFIL")) == 0`, `gan_2.prg:10376`) — nos CDs operados via WMS, a
  divergência é tratada pelo próprio retorno do WMS (`wms_retorno_carga`), não por este atalho.
  **[INFERÊNCIA]**: o código não deixa explícito como o WMS resolve devolução total; presumivelmente
  o WMS já filtra/rejeita a carga antes de retornar dados ao GAN.
- Para devolução **parcial** (alguns itens ok, outros faltantes/avariados), o fluxo segue para
  `ProcessaDETENTLIB_EntradaNF()` por item — não aprofundado neste documento (fora do escopo
  CARGAENTCP/contabilização), mas o nome e os parâmetros (`lDevolver`, `nQtdeDev`, `nQtdeDevAv`)
  indicam que a lógica de reserva técnica/estoque trata separadamente "faltante" (`qtdedev`) de
  "avariado" (`qtdedev_av`).

### 1.6 Observações e anti-padrões — Agendamento de Carga

- **Exclusão sempre física, nunca lógica** — tanto ao excluir uma carga inteira quanto ao remover uma
  NF individual, o código faz `DbDelete()`/`DELETE FROM` — não há campo de cancelamento lógico em
  `CARGAENT`/`CARGAENTCP`. Isso significa que não há trilha de auditoria de "cargas que foram
  canceladas" dentro dessas tabelas — quem excluiu e quando fica apenas em log de sistema (se
  houver), não no dado. **[VALIDAÇÃO HUMANA RECOMENDADA]**
- **Numeração diária reaproveitável por filial** implica que "carga 123" não identifica uma carga de
  forma global — a chave de negócio real é sempre `CARGA+DATA+FILIAL`. Uma reescrita em Java deve
  usar uma chave técnica própria (UUID/sequence global) e tratar o número exibido ao operador como
  apenas um "número do dia", nunca como identificador único de registro.
- **Duas portas de entrada para a mesma tabela**: `cargaent()` (`gan_1.prg`) cria/agenda cargas;
  `entradanf()` (`gan_2.prg`) conta, fecha e efetiva. As duas rotinas duplicam trechos de código quase
  idênticos (por exemplo, a lógica de exclusão de carga aparece copiada 3 vezes dentro de
  `gan_1.prg` sozinho: linhas 267-287, 570-591, 606-628) — forte candidato a refatoração/DRY na
  reescrita.
- **A geração do remito (`ERENT`) fica fora da rotina que efetiva a carga** — a efetivação em
  `entradanf()` apenas marca `cargaentcp->efetiva` e delega a criação do documento fiscal a rotinas
  de biblioteca não mapeadas aqui. Qualquer reescrita do fluxo de "carga → remito" precisa de um
  levantamento dedicado dessas rotinas de biblioteca (`ganlib1.prg` e correlatas) por `nTipoOper`.

---

## 2. Contabilização Automática para SAP (ECADMOVSAPI / FSAPCTB)

### 2.1 Visão geral corrigida: múltiplos mecanismos paralelos, não uma engine única

Ler o código revela que "contabilização automática para SAP" não é um pipeline único, mas **pelo
menos três mecanismos distintos e não totalmente integrados**, que coexistem no sistema:

| Mecanismo | Arquivo(s) | O que faz | Toca `FSAPCTB`? | Toca `ECADMOVSAPI`? |
|---|---|---|---|---|
| **(A) `contabiliza()`** — interface de arquivo texto legado | `ganlib2.prg:23734-24270` | Dispatcher gigante (60+ tipos de documento) que gera arquivos `.txt`/`.ger`/`.err` em pastas `r3/geral/`, `r3/pa/` etc., um por tipo de lançamento (ex.: `n1`=NF Saída, `n2`=NF Entrada, `fr`=Frete, `gx`=Garantia...) | **Não** | **Não** |
| **(B) `AtuBaseSAP()`** — importador de arquivo para `FSAPCTB` | `libcontabil.prg:25-262` | Importa arquivos texto de largura fixa (`sap*.txt`, formato SDF) de `r3/base/sap/` **diretamente para dentro de `FSAPCTB`** via `APPEND FROM ... SDF` | **Sim — é quem escreve** | Não |
| **(C) `atualizabasectb.prg`** — processador da fila `FSAPCTB → FMOVCTB` | `atualizabasectb.prg` (programa batch `Main()`) | Lê `FSAPCTB` (tipos `DR`/`KR`), decodifica `REFERENCIA`, resolve o documento de origem e grava em `FMOVCTB` | **Sim — leitor** | Não |
| **(D) `ECADMOVSAPI` como tabela de regras/fórmulas** | `bi_carga_lancamentos.prg`, `rel_sup_cutoff_receitas.prg`, `sap_cont_auto.prg` (função `..._cat42_planoContab`) | Cada consumidor busca `ECADMOVSAPI` por `ICOD+ISUBCOD(+INIVEL)` e interpreta `ICAMPO`/`ICTADB`/`ICTACR` **à sua própria maneira** (ver 2.5) | **Não**, nenhum desses três grava em `FSAPCTB` | **Sim — leitores diretos** |
| **(E) `sap_cont_auto.prg`** — reconciliação manual de CSV (CAT42/BITSYS) | `sap_cont_auto.prg` | Tela onde o operador seleciona manualmente um arquivo `.csv` recebido (pasta `_SAP_PATH_CAT42`/`_SAP_PATH_GERAL`) e clica Enter para processá-lo linha a linha, gravando em tabelas temporárias `TMP_SAP_CONT_AUTO_*` | **Não** | **Sim** (só dentro de `sap_cont_auto_cat42_planoContab`) |

Ou seja: **nenhuma rotina do código-fonte GAN inspecionado grava diretamente em `FSAPCTB`** (busca
por `fsapctb->(DbAppend())`/`INSERT INTO fsapctb` em todo o repositório não retornou nenhuma
ocorrência). `FSAPCTB` é alimentada **exclusivamente por importação de arquivo texto externo**
(mecanismo B, seção 2.2) — os arquivos `sap*.txt` são produzidos por um processo fora do escopo do
código-fonte GAN (presumivelmente uma extração do lado SAP/MASTERSAF, dado o comentário de cabeçalho
de `atualizabasectb.prg`: *"Essa Rotina Alimentara a Base de Informações no MASTERSAF"*).
**[INFERÊNCIA]**: a origem exata do arquivo `sap*.txt` (processo, sistema ou job que o gera) não foi
localizada no código-fonte disponível — provavelmente um job externo ao GAN. **[VALIDAÇÃO HUMANA
RECOMENDADA]**.

Isso corrige diretamente a inferência da Fase 1 de que `sap_cont_auto.prg` "gera lançamentos que
alimentam `FSAPCTB`" — o nome do arquivo sugere isso, mas o conteúdo mostra uma tela de reconciliação
manual de CSV para um formato bancário específico ("CAT42"/"BITSYS"), sem nenhuma relação de escrita
com `FSAPCTB`.

### 2.2 Como `FSAPCTB` é realmente alimentada — `AtuBaseSAP()` (`libcontabil.prg:25-262`)

Rotina batch (chamada `Function AtuBaseSAP(pIncremental, pLinMsg)`), com dois modos:

- **`pIncremental == "S"`**: antes de importar, expurga registros antigos de `FSAPCTB`. Calcula a
  menor data entre os arquivos pendentes na pasta e, se essa data for mais recente que `Date()-60`,
  força `cMenorDt := Date()-60` — ou seja, **mantém um histórico rolante de 60 dias** em `FSAPCTB`
  (`libcontabil.prg:71-82`), apagando (`DELETE FROM fsapctb WHERE dtregistro <= ?` no caminho Oracle,
  ou loop `DbDelete()` no caminho DBF) tudo mais antigo.
- Varre a pasta `r3/base/sap/` por arquivos `sap*.txt`. Para cada arquivo, **antes de importar**,
  apaga qualquer registro já existente em `FSAPCTB` com a mesma `dtregistro` (extraída do próprio
  nome do arquivo, posições 4-11) — proteção de idempotência por **substituição total do dia**, não
  por deduplicação registro a registro. Em seguida faz `SELECT fsapctb; APPEND FROM &cFile SDF` —
  importação nativa de arquivo texto de largura fixa para dentro da tabela (`libcontabil.prg:116-161`).
  Ao final, renomeia o arquivo de `.txt` para `.ok` (mantém como histórico, não apaga).
- Depois de importar, para cada registro novo (a partir do `RecNo()` salvo antes da importação),
  decodifica o prefixo de `REFERENCIA` (mesma lógica de `"NS"`/`"NE"` vista em `atualizabasectb.prg`,
  ver 2.3) e, se o parâmetro `MSAFX_DOC_SAP` está habilitado, **atualiza as tabelas `SAFX07`/`SAFX08`**
  (domínio de nota fiscal eletrônica/SEFAZ) com o número de controle do documento SAP recém-chegado —
  ou seja, este é também o ponto que fecha o círculo "SAP confirmou o lançamento contábil" →
  "atualiza o status do documento fiscal correspondente no GAN". (`libcontabil.prg:190-221`)

### 2.3 Decodificação de `REFERENCIA` — confirmada exatamente como a Fase 1 hipotetizou

`atualizabasectb.prg:69-77` confirma, com `SubStr()` explícitos, o layout de posição fixa:

```
SubStr(referencia, 1, 2)  → prefixo do tipo: "NS" (Saída) | "NE" (Entrada) | código de serviço (_CodSrv)
SubStr(referencia, 3, 1)  → empresa (1 char)
SubStr(referencia, 4, 2)  → filial (2 chars)
SubStr(referencia, 6, 6)  → número do documento (6 chars)
SubStr(referencia, 12, 2) → série (2 chars)
```

Uma sutileza não visível sem ler o código: a chave usada para buscar **`ERENT`** (`cChaveErent`) não
é a concatenação direta dessas posições — insere **3 espaços em branco** entre filial e documento
(`SubStr(...,4,2) + "   " + SubStr(...,6,6) + SubStr(...,12,2)`, `atualizabasectb.prg:74-77`),
enquanto a chave para `FRSAID` (`cChave`) não tem esse preenchimento. Isso indica que a Ordem 2 de
`ERENT` tem um campo extra de 3 posições entre `TFIL` e `TDOCINT` que não existe (ou não é usado) na
chave equivalente de `FRSAID` — relevante para quem for reimplementar os índices em Java/SQL.
**[INFERÊNCIA]**: o conteúdo exato desse campo de 3 posições não foi identificado; pode ser um campo
de tipo de documento fixo em branco para NF de entrada.

### 2.4 Fila `FSAPCTB → FMOVCTB` — `atualizabasectb.prg`

Programa batch (`Function Main()`), com proteção contra execução concorrente
(`IsRunning("atualizabasectb.xhb")`). Fluxo:

1. Reprocessa uma **janela deslizante fixa de 15 dias** (`dDtRegistro := Date()-15`,
   `atualizabasectb.prg:40`) — **todo** registro de `FSAPCTB` dos últimos 15 dias é reexaminado a
   cada execução, não apenas os "novos".
2. **Filtra por `TIPO IN ("DR", "KR")`** — qualquer outro valor de `TIPO` em `FSAPCTB` (por exemplo
   `"DZ"`/`"ZQ"`, vistos sendo lidos/excluídos explicitamente em `monitora_xml_gan.prg:2202,2221`
   e `relsap.prg:775,779,813,817`) é **ignorado por esta rotina** — ou seja, `FSAPCTB` guarda tipos de
   lançamento que este processo específico nunca vai promover para `FMOVCTB`.
3. Para cada registro elegível, decodifica `REFERENCIA` (seção 2.3) e resolve o documento de origem:
   - `"NS"` → busca em `FRSAID`; conta contábil fixa `"11232002"` (comentário: *"NF Saida (Ativo)"*).
   - `"NE"` → busca em `ERENT`; conta contábil **também fixa em `"11232002"`**, com o comentário do
     código **literalmente copiado** do ramo de saída (*"// Conta Contabil - NF Saida (Ativo)"* dentro
     do bloco de entrada, `atualizabasectb.prg:99`) — indício de copiar-e-colar não revisado; **não
     está claro se a intenção era usar a mesma conta para entrada e saída ou se é um erro de
     comentário/valor herdado**. **[VALIDAÇÃO HUMANA RECOMENDADA]**
   - Prefixo presente em `regua("_SERVICOS")` → busca em `FRSERV_C`/`FRSERV`; conta contábil fixa
     `"32001001"` (*"NF Servico"*).
   - **Qualquer outro prefixo não reconhecido**: `lOK` permanece `.F.`, o registro é **silenciosamente
     ignorado** — sem log, sem alerta, sem contador de erro. Esta é a resposta à pergunta "o que
     acontece quando não há regra": para esta fila específica, **não há fallback nem erro — o
     lançamento simplesmente nunca chega a `FMOVCTB`**.
4. **Idempotência**: o `DbAppend()` em `FMOVCTB` só ocorre se `!fmovctb->(DbSeek(fsapctb->docto +
   fsapctb->referencia))` — ou seja, a chave natural `DOCTO+REFERENCIA` já existente em `FMOVCTB`
   impede duplicação, mesmo reprocessando a mesma janela de 15 dias a cada execução. **Não existe
   nenhum campo de status (`PENDENTE`/`PROCESSADO`) em `FSAPCTB`** sendo atualizado por esta rotina —
   a idempotência depende inteiramente dessa checagem do lado `FMOVCTB`, nunca de marcar o registro de
   origem como "já tratado". (`atualizabasectb.prg:118-132`)
5. Ao final, se estiver em ambiente Oracle, limpa a tabela temporária de trabalho (`DelTmpOra`).

### 2.5 Como `ECADMOVSAPI` é consultada na prática — a "chave composta" e a interpretação de `ICAMPO`

A chave de busca confirmada em `bi_carga_lancamentos.prg:945-949` (caminho SQL) e
`rel_sup_cutoff_receitas.prg:536-537` é **`ICOD + ISUBCOD`**, com **`INIVEL` como discriminador
opcional adicional** quando mais de uma regra compartilha o mesmo `ICOD+ISUBCOD` — não apenas um
"nível de prioridade" como a Fase 1 supôs, mas um **seletor de escopo de aplicação da regra**:

- Em `rel_sup_cutoff_receitas.prg:539`, `ecadmovsapi->inivel == "C"` faz a regra ser aplicada **uma
  vez por documento (cabeçalho)**, usando campos de `FRSAID` (a nota como um todo); qualquer outro
  valor de `INIVEL` faz a mesma regra ser aplicada **uma vez por item de nota** (`FRSCOMP`), com um
  conjunto rico de variáveis calculadas por item disponibilizado ao contexto (valor do produto,
  valores de garantia GI/GS/GT/GP/GX/GY/GQ, encargos AVP etc., `rel_sup_cutoff_receitas.prg:567-616`).

O campo **`ICAMPO`** não é uma fórmula autocontida — é **texto interpretado via operador macro `&`
do xHarbour** (equivalente a um `eval()` de código), e cada rotina consumidora prepara suas **próprias
variáveis locais com nomes específicos** antes de avaliá-lo, então `ICAMPO` só funciona corretamente
se o texto gravado no banco referenciar exatamente os nomes de variável que aquele consumidor
específico deixou no escopo no momento do `&(...)`. Duas evidências diretas:

- `rel_sup_cutoff_receitas.prg:540,618`: `IF round( &(ecadmovsapi->icampo), 2) <> 0` — o texto de
  `ICAMPO` é avaliado como expressão numérica no contexto local da rotina (que tem `nValorProd`,
  `nValorGI`, `nValorGS` etc. como variáveis disponíveis).
- `bi_carga_lancamentos.prg:919,954`: `cValor := AllTrim(StrTran(Lower(ECADMOVSAPI->icampo), "date()",
  "fnfserv->fnfdt"))` — **antes** de macro-avaliar, esta rotina faz uma **substituição textual** do
  literal `"date()"` (armazenado em `ICAMPO`) pela expressão `"fnfserv->fnfdt"`, ou seja, `"date()"`
  funciona como um **token-placeholder convencionado** ("data relevante deste tipo de documento"),
  não uma chamada de função real a ser executada — e cada consumidor decide para que campo real esse
  placeholder deve apontar no seu próprio contexto. Isso confirma e aprofunda a observação da Fase 1:
  não existe uma linguagem de fórmula única e um motor central — é **convenção implícita mantida
  manualmente entre quem cadastra `ECADMOVSAPI` e cada rotina consumidora**, o que é uma fonte alta de
  risco de regressão silenciosa (uma nova rotina consumidora que não souber substituir `"date()"`
  corretamente vai tentar executar `Date()` como chamada de função real — o que até funciona
  sintaticamente em Harbour, mas retorna a data do sistema no momento do processamento batch, não a
  data do documento).

Os campos **`ICTADB`/`ICTACR`** (conta débito/crédito) também podem ser não-numéricos: em ambos os
consumidores (`bi_carga_lancamentos.prg:924-929,958-963`, `rel_sup_cutoff_receitas.prg:559-560,637-
638`), o código testa `SoTemNumero()` — se o valor é puramente numérico, usa como código de conta
contábil (`StrZero(Val(...), tamanho)`); senão, trata como um **token-coringa**: se o texto bate com
a lista em `Regua("_BI_CLIENTE_ENTRA")` (parâmetro de sistema com lista de coringas aceitos), a conta
final é substituída pelo valor de outro parâmetro, `Regua("_BI_CLIENTE_SAIDA")`. Ou seja, **até a
conta contábil pode ser paramétrica-sobre-paramétrica** (`ECADMOVSAPI` aponta para um "apelido" cujo
valor real mora em `GANREGUA`, não na própria `ECADMOVSAPI`). **[VALIDAÇÃO HUMANA RECOMENDADA]**:
mapear todos os valores possíveis de `_BI_CLIENTE_ENTRA`/`_BI_CLIENTE_SAIDA` em produção antes de
qualquer reescrita.

### 2.6 `ECADMOVSAPC` — tabela intermediária "código → regra" usada por `sap_cont_auto.prg`

`sap_cont_auto_cat42_planoContab()` (`sap_cont_auto.prg:1510-1543`) revela uma **terceira tabela**,
`ECADMOVSAPC`, que não estava documentada na Fase 1: um cadastro de até ~99 parâmetros de sistema
nomeados `_SAP_CONT_AUTO_NN` (lidos de `GANREGUA` via `WHERE SUBSTR(rvar,1,15) =
'_SAP_CONT_AUTO_'`), cujo **valor** (`rvalor`) é usado para buscar `ECADMOVSAPC` e obter
`CCOD+CSUBCOD` (a chave real de `ECADMOVSAPI`) e `CTIPDOC`. Essa cadeia de indireção
(`GANREGUA` parâmetro → `ECADMOVSAPC` código → `ECADMOVSAPI` regra) é montada **uma única vez por
sessão** em uma variável `STATIC aContas`, cacheada em memória — alterações de parametrização feitas
em produção só passam a valer depois que o processo em execução for reiniciado. **[VALIDAÇÃO HUMANA
RECOMENDADA]**: confirmar se isso é conhecido/aceito operacionalmente (ex.: reinício diário do
processo) ou se é uma fonte real de "a regra não pegou" reportada por usuários.

Esse mecanismo é usado **exclusivamente dentro do fluxo de importação manual de CSV** descrito em 2.7
— não tem relação com a fila `FSAPCTB`/`FMOVCTB` da seção 2.4.

### 2.7 `sap_cont_auto.prg` — reconciliação manual de arquivo CAT42/BITSYS (não é engine automático)

Apesar do nome, esta tela (`FUNCTION sap_cont_auto()`, `sap_cont_auto.prg:10-48`) é um utilitário
**operado manualmente**: lista arquivos `.csv` de uma pasta (`_SAP_PATH_CAT42` para o tipo "BITSYS",
`_SAP_PATH_GERAL` para o tipo "GERAL") em um `TBrowse`, e só processa o arquivo selecionado quando o
operador pressiona **Enter** (`sap_cont_auto.prg:142`). O processamento (`sap_cont_auto_cat42_Processa`,
linhas 157-436):

1. Lê o CSV linha a linha, valida cada coluna (tipo de NF, tipo de imposto, número da NF, CNPJ, chave
   de acesso NFe, SKU, valor) contra o cadastro fiscal (`ERENT`/`ERECOMP`/`FRSAID`/`FRSCOMP`),
   acumulando erros de validação em `aErros` por linha (ex.: *"SKU nao localizado na nota informada"*,
   *"VALOR deve ser maior que 0"*).
2. **Só se a linha inteira não teve nenhum erro**, monta duas entradas (débito e crédito) via
   `sap_cont_auto_cat42_planoContab()` (seção 2.6). **Se a regra contábil não for localizada para a
   combinação `TIPO_NF+TIPO_IMP` da linha, o processamento do arquivo inteiro é abortado** com
   *"Plano de Contabiliacao 42 nao localizado.^Arquivo de Interface nao podera ser gerado."*
   (`sap_cont_auto.prg:384`) — ou seja, ao contrário da fila `atualizabasectb.prg` (que ignora
   silenciosamente linhas sem regra), aqui a ausência de regra é um **erro bloqueante para todo o
   lote**, não apenas para a linha.
3. As linhas válidas são gravadas em tabelas temporárias `TMP_SAP_CONT_AUTO_CAT42`/
   `TMP_SAP_CONT_AUTO_GERAL` (não em `FSAPCTB`), que alimentam a geração de um arquivo de interface
   (`sap_cont_auto_gera_interf`, linha 1221) — presumivelmente outro arquivo texto para o SAP,
   seguindo o mesmo padrão de "arquivo de interface" do mecanismo (A). **[NÃO APROFUNDADO]**: o
   formato exato do arquivo gerado por `sap_cont_auto_gera_interf` não foi lido em detalhe (fora do
   escopo declarado de `ECADMOVSAPI`/`FSAPCTB`).

### 2.8 `contabiliza()` — o gatilho chamado a partir da efetivação de carga (ganlib2.prg:23734-24270)

Citado porque é o ponto de conexão entre a Seção 1 (carga) e a Seção 2 (contabilização): ao efetivar
uma entrada FBA (`ENTRADA_75_FBA`), `entradanf()` chama `contabiliza("E", chave)`
(`gan_2.prg:13254`). Essa função é um dispatcher genérico usado por **dezenas** de tipos de
lançamento em todo o sistema (não só entrada de NF — vendas, garantias, fretes, rebates, cashback
etc., `ganlib2.prg:23811-23975`), cujo efeito é **gerar um arquivo texto** (`.ger`→`.txt`/`.err`) em
uma pasta específica por tipo (`cFile`, ex. `"n2"` para NF Entrada) dentro de `r3/geral/` ou
`r3/pa/`. **Confirmado por grep dentro do corpo inteiro da função: `contabiliza()` não referencia
`FSAPCTB` nem `ECADMOVSAPI` em nenhum ponto** — é inteiramente o mecanismo (A) da tabela da seção 2.1,
desacoplado da cadeia `ECADMOVSAPI → FSAPCTB → FMOVCTB`. Isto reforça o achado central: **o sistema
tem pelo menos duas interfaces SAP paralelas e não integradas entre si** (arquivo `contabiliza()` de
um lado; base `FSAPCTB` alimentada externamente e processada por `atualizabasectb.prg` do outro), e a
efetivação de uma entrada de carga aciona apenas a primeira.

### 2.9 Rotinas leitoras/consumidoras de `FSAPCTB` (confirmação por grep, não lidas em profundidade linha a linha)

Todas as demais rotinas encontradas referenciando `FSAPCTB` são **consultas** (relatórios, telas de
monitoramento, funções auxiliares de "número de controle do documento SAP"), nunca escrita:

- `funcoesmastersaf.prg` — busca em `FSAPCTB` (por `REFERENCIA`+`TIPO`, com `DOCTOEST` vazio) o
  "número de controle" (`DOCTO`) de um documento já contabilizado, para compor o layout de exportação
  MASTERSAF. (`funcoesmastersaf.prg:1517-1573,7176-7178`)
- `relsap.prg` — relatório de conferência SAP x GAN, soma valores de `FSAPCTB` por conta/chave de
  lançamento e monta o intervalo de datas do arquivo a partir de `MIN`/`MAX(dtregistro)`.
  (`relsap.prg:37-119,677-846`)
- `lista_pend_tcrec.prg` — cruza `FSAPCTB` (por `REFERENCIA = jserie+Str(jchaveserv,9)`, layout de
  chave **de serviço**, sem os prefixos `"NS"/"NE"`) com `TLOJMOV` para identificar lançamentos de
  serviço já cancelados/baixados (`TIPO IN ("DZ","ZQ")`) e assim decidir se um título de conta a
  receber ainda está de fato pendente. (`lista_pend_tcrec.prg:53-176`)
- `cor_rel_nop.prg` — relatório de correção/conferência de "NOP" (natureza de operação), cruza
  `FSAPCTB` por `REFERENCIA` e conta contábil (`CTARAZCONT`) para casos hardcoded (`"0011219998"`,
  `"031001054"`, `"0033001007"`). A função `podereprocessar()` deste mesmo arquivo, apesar do
  comentário dizer que documentos resolvidos manualmente "devem ser incluidos na tabela fsapctb para
  nao reprocessar", na verdade **consulta uma tabela diferente, `FCTBCTL`** — indício de comentário
  desatualizado em relação ao código (a tabela de controle de exceções manuais migrou de nome/lugar e
  o comentário não foi corrigido). (`cor_rel_nop.prg:223-239`)
- `monitora_xml_gan.prg`, `gera_arq_dia_safx.prg`, `ger_mail_rnop.prg`, `consulta_financeiro_pix.prg`,
  `basecontcron.prg`, `rel_nop.prg`, `cad_mastersaf.prg`, `ganlib5.prg` — todas apenas abrem/consultam
  `FSAPCTB` (`tb("fsapctb")`, `DbSeek`, `SELECT`), sem nenhuma gravação. `basecontcron.prg` em
  particular parece ser um script de cron que só lê a última `dtregistro` gravada (provavelmente para
  decidir a janela de outro processamento). **[NÃO APROFUNDADO]** em detalhe linha a linha — papel
  confirmado apenas como "leitor" via grep.

---

## 3. Mensagens de erro/alerta citadas literalmente (índice de conferência rápida)

| Mensagem | Contexto | Fonte |
|---|---|---|
| "Lamento, esta carga nao esta' cadastrada..." | Número de carga digitado não existe hoje/filial | `gan_1.prg:247` |
| "Carga ja' fechada, impossivel exclui-la." | Tentativa de excluir carga já fechada | `gan_1.prg:254` |
| "ATENCAO! Confirma a exclusao da carga nr. X ?" | Confirmação final de exclusão de carga | `gan_1.prg:267` |
| "Carga excluida com sucesso!" | Exclusão de carga concluída | `gan_1.prg:286` |
| "Carga ja fechada, deseja continuar (somente consulta)?" | Abrir carga fechada em modo consulta | `gan_1.prg:294` |
| "Nao foi possivel identificar o numerador da carga!" | Falha ao obter numerador diário da carga | `gan_1.prg:411` |
| "Nota fiscal Crossdocking, não permitida nesta carga!" / "...esta carga somente permite NF Crossdocking!" | Mistura de NF cross-docking e normal na mesma carga (Cajamar 3 / Estoque Regional) | `gan_1.prg:673,680,683` |
| "Nesta carga e' permitida somente notas que possuam numero de serie dos produtos!" / "...que NAO possuam..." | Mistura de NFs com/sem controle de série na mesma carga | `gan_1.prg:693,696` |
| "Esta Nota Fiscal ja' esta' lancada na carga: N" | NF já agendada em outra carga do dia | `gan_1.prg:705` |
| "Nota Fiscal nao pertence a esta filial." | NF de filial diferente da carga | `gan_1.prg:730` |
| "Carga depende de reetiquetagem." | Produto marcado para reetiquetagem detectado ao agendar | `gan_1.prg:839` |
| "Nao foi possivel realizar o fechamento da carga sem o retorno do WMS!" | Fechamento de carga sem confirmação prévia do WMS (`INTERF03ESBGAN`) | `gan_2.prg:9824` |
| "Voce nao digitou todos os itens." | Fechamento de carga com itens não contados | `gan_2.prg:9892` |
| "Carga ja Fechada !!!" | Nova tentativa de fechar carga já fechada | `gan_2.prg:9991` |
| "Antes de efetivar a entrada, voce deve acessar a opcao^REGISTRAR CONTAGEM FISICA DOS ITENS" | Efetivação sem contagem física prévia | `gan_2.prg:10000` |
| "Nao sera possivel efetivar a entrada da carga ^ ate que seja executado o ajuste das divergencias encontradas." | Pendência de conferência de dimensão de embalagem | `gan_2.prg:10102` |
| "ATENCAO!^Ja consta lancamento de uma Nota Fiscal com^este numero e serie para o fornecedor: X" | Duplicidade de remito (`ERENT` não cancelado já existe) | `gan_2.prg:10344` |
| "Fornecedor nao enviou o xml!^Contacte-o!" | XML da NFe de entrada não localizado | `gan_2.prg:10173` |
| "Tipo de Movimento X nao previso para entrada !" | `ENTLIB->TIPODOC` sem mapeamento de tipo de operação | `gan_2.prg:10224` |
| "DEVOLUCAO TOTAL DA NOTA: Utilizar a propria nota fiscal do fornecedor." | Todos os itens da NF foram recusados no recebimento | `gan_2.prg:10508` |
| "Nota fiscal ja' efetivada nesta carga !" | Reefetivação de NF já processada | `gan_2.prg:10135` |
| "Plano de Contabiliacao 42 nao localizado.^Arquivo de Interface nao podera ser gerado." | Linha de CSV sem regra correspondente em `ECADMOVSAPI`/`ECADMOVSAPC` — aborta o arquivo inteiro | `sap_cont_auto.prg:384` |
| "Nao foi encontrado arquivo com a extensao .csv na pasta X" | Pasta de importação CAT42/GERAL vazia | `sap_cont_auto.prg:100` |

---

## 4. Pontos que exigem validação humana antes de reescrever em Java

1. **Confirmar a origem do arquivo `sap*.txt`** consumido por `AtuBaseSAP()` (`libcontabil.prg:25`) —
   quem gera esse arquivo (processo/job/sistema), com que periodicidade, e se há garantia de entrega
   (retry, monitoramento) — este é o único ponto de entrada de dados em `FSAPCTB` encontrado no
   código-fonte GAN, e não foi possível localizar o processo gerador dentro deste repositório.
2. **Conta contábil `"11232002"` usada tanto para NF de Saída quanto para NF de Entrada** em
   `atualizabasectb.prg:88,99`, com o comentário da entrada sendo uma cópia literal do comentário da
   saída — confirmar com o time contábil/SAP se é intencional (mesma conta-ativo para os dois fluxos)
   ou um erro de manutenção herdado.
3. **Mapear os tipos de `FSAPCTB->TIPO` fora de `{"DR","KR"}`** (ex.: `"DZ"`, `"ZQ"`, vistos sendo
   lidos/filtrados por outras rotinas) — `atualizabasectb.prg` os ignora silenciosamente; é preciso
   confirmar se algum outro processo (não encontrado neste levantamento) os promove para `FMOVCTB`,
   ou se eles nunca chegam à contabilidade GAN por design (ex.: tratados só do lado SAP).
4. **Convenção implícita de `ICAMPO`** (seção 2.5): o texto armazenado em `ECADMOVSAPI->ICAMPO`
   (incluindo o token `"date()"`) só produz o resultado correto se o consumidor souber, por
   convenção não documentada, quais variáveis/substituições preparar antes do `&(...)`. Antes de
   migrar essa tabela para uma "engine de regras" em Java, é necessário levantar **todos** os
   consumidores de `ECADMOVSAPI` (não só os três lidos aqui) e o dicionário completo de
   variáveis/tokens que cada um espera.
5. **Contas "coringa" via `Regua("_BI_CLIENTE_ENTRA"/"_BI_CLIENTE_SAIDA")`** (seção 2.5) — mapear os
   valores reais de produção antes de decidir se isso vira uma tabela de tradução explícita no sistema
   novo.
6. **Cache estático `aContas` em `sap_cont_auto_cat42_planoContab()`** (seção 2.6) — confirmar se a
   parametrização de `_SAP_CONT_AUTO_*`/`ECADMOVSAPC` muda com o processo em execução há muito tempo
   (risco de regra desatualizada em memória) ou se o processo é sempre de vida curta.
7. **Geração de `ERENT` (remito) durante `EFETIVA_ENTRADA`** (seção 1.4) não foi localizada como
   `DbAppend` direto — presume-se delegada a `Reg_NF_Ent_LF()`/`Reg_NF_Estoq()` (`ganlib1.prg`) e/ou
   outras rotinas específicas por `nTipoOper`, não lidas neste levantamento. Necessário para qualquer
   reescrita completa do fluxo "carga → remito".
8. **Exclusão sempre física em `CARGAENT`/`CARGAENTCP`** (seção 1.6) — sem trilha de auditoria no
   próprio dado; decidir se a reescrita deve introduzir soft-delete.
9. **Comentário desatualizado em `cor_rel_nop.prg:226`** referenciando `fsapctb` para um controle que
   na verdade usa a tabela `fctbctl` — sinal de que a documentação inline do próprio sistema legado
   não é confiável como fonte única; todo comentário deve ser cruzado com o código real antes de
   virar regra de negócio no sistema novo.
10. **Bloqueio de fechamento de carga sem retorno WMS** (`INTERF03ESBGAN`, `gan_2.prg:9814-9827`) —
    confirmar se `INTERF03ESBGAN` é uma tabela de integração ainda ativa em todos os CDs ou específica
    de uma fase de projeto (o nome sugere uma interface pontual "ESB GAN").
