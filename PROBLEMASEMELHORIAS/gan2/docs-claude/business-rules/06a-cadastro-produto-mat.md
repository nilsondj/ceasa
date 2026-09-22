# Cadastro Central de Produto (MAT/ECADMAT) — Ciclo de Vida e EAN/Código de Barras

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do GAN (Fast Shop),
> banco Oracle. Complementa o levantamento de dados em
> [`data-model/05-catalogo-produtos-cadastros-tecnicos.md`](../data-model/05-catalogo-produtos-cadastros-tecnicos.md)
> (tabela `MAT`/`ECADMAT`, chave `MFAB+MCOD`). Este documento cobre **regras de negócio** (não
> apenas estrutura de dados): validação de cadastro, ciclo de vida do produto (ativo/inativo, fora
> de linha, substituição) e o subsistema de EAN/código de barras (`ECADBAR`, `EPREEAN`).
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. Trechos sem confirmação direta no código
> estão marcados **[INFERÊNCIA]**.

## Metodologia e escopo efetivo

Leitura integral de `cad_codbar.prg`, `ean_coleta.prg`, `duplica_dados.prg` e `alt_old.prg`
(arquivos pequenos indicados como núcleo do escopo). Os arquivos `gan_1.prg`, `gan_2.prg`,
`gan_23f.prg`, `gan_467.prg`, `gan_467_old.prg`, `gan_5d.prg` foram triados por `grep` antes da
leitura, conforme instruído — a maioria mostrou-se de fato "nome enganoso" para este escopo
(uso majoritário de `fcadtab`, tabela de preços/vendas, sem relação com ciclo de vida do
cadastro de produto ou EAN):

- **`gan_2.prg`, `gan_467.prg`, `gan_467_old.prg`, `gan_5d.prg`**: sem trecho relevante ao escopo
  (uso de `mat->` limitado a leituras de descrição/unidade em telas de venda/nota, e uso extenso de
  `fcadtab` apenas para tabela de preços). **Pulados.**
- **`gan_1.prg`**: majoritariamente fora de escopo (relatórios de compra/estoque, `fcadtab`), mas
  contém 1 trecho relevante lido em profundidade — bloco de gravação do cadastro de produto de
  serviço/garantia (linhas ~4270-4330, ver seção "Campo `MATIVO`" abaixo) — e um trecho de leitura
  de `MFLIN`/`M_OLD` usado apenas para exibição em relatório (linhas 1186-1188), sem lógica de
  escrita.
- **`gan_23f.prg`**: contém a tela real de manutenção de "Fora de Linha" (`Procedure CUST2_10`,
  linhas ~4103-4400) — é a principal fonte de regras de ciclo de vida documentada aqui, apesar do
  restante do arquivo (milhares de linhas) ser sobre `fcadtab`/condições de pagamento, fora de
  escopo.
- **`ganlib1.prg`-`ganlib6.prg`**: o grep por `cadmat|grava_mat|altera_mat|ean|codbar|foralinha|substitu`
  filtrado por nomes de `FUNCTION`/`STATIC FUNCTION` não retornou uma função central óbvia de
  "grava produto" nessas bibliotecas. A função central de gravação do cadastro de produto está,
  na verdade, em **`libintegra.prg`** (integração MDM, fora da lista original, mas descoberta ao
  rastrear quem escreve `MFLIN`/`M_OLD`/`MNEWCOD`/`MBLOQPE`/`MATIVO` — ver seção dedicada). Dentro
  de `ganlib1.prg` e `ganlib2.prg` foram localizadas e lidas as funções de validação/geração de EAN
  (`vdean2`, `digean`, `digean2`, `dvUPC`, `gera_ean`, `validaEAN`) e a tela manual de cadastro de
  código de barras (`cadcodbar`, `ganlib2.prg:8002`), que é a rotina efetivamente chamada por
  `cad_codbar.prg`.
- **`duplica_dados.prg`**: lido integralmente conforme instruído, mas **não tem relação com o
  cadastro central de produto (MAT) nem com EAN**. É uma rotina one-off (RFS35636, "Cajamar 3") que
  duplica parametrização logística/entrega (`ECIDENT`, `ECIDENT_LEI`, `FLIMIT_ETG`, `ECIDENTCEP`,
  `B_CANAL_LIMITE_PEDIDO`, `CADAGENDA`, `FCONFIGCORREIO`) do CD "133" para o CD "05" na primeira
  execução. Nenhuma tabela do domínio de produto é tocada. Documentado aqui apenas para registrar
  que foi lido e descartado do escopo, conforme instruído.

---

## MDM como fonte de verdade do cadastro (achado estrutural)

O achado mais importante para a reescrita: **desde ~2013/2014 o cadastro de produto não é mais
inserido diretamente por telas do GAN — é recebido via fila MQ do sistema MDM (Master Data
Management) e gravado por `libintegra.prg`, função `mdm_integra_cadprod()`** (`libintegra.prg:11010`)
e sua cadeia `MDM_Gera_variaveis_CadProd()` → `MDM_valida_CadProd()` → `MDM_gravar_dados_CadProd()`
(produtos simples) / `MDM_gravar_dados_Conjuntos()` (kits/conjuntos).

Evidência direta: praticamente toda tela manual de cadastro/alteração de produto no GAN tem uma
guarda `lMdmAtivo` que **bloqueia a operação manual** quando o MDM está ativo:
```
Local lMdmAtivo:= MyAt("SIM",Regua("_MDMATIVO")) > 0
If lMdmAtivo
   MyAlert("MDM ATIVO...^ Alteracao, Inclusao ou Exclusão somente pelo sistema MDM")
   Return Nil
EndIf
```
Confirmado em `ean_coleta.prg:34-37`, `alt_old.prg:18,35-38`, e em outras telas de manutenção de
produto (`gan_1.prg`, `gan_23f.prg`, `gan_467.prg` — via grep amplo, não lidas em detalhe por
estarem fora do escopo). A régua `_MDMATIVO` (parâmetro de sistema) é a chave de feature-flag: se
"SIM", o MDM é a única via de entrada para dados cadastrais; as telas legadas do GAN ficam somente
para consulta/casos residuais (validação de EAN físico, cancelamento de valid, reativação de
código antigo — os próprios 4 arquivos centrais deste levantamento).
**[INFERÊNCIA]**: não foi possível confirmar em produção se `_MDMATIVO` está atualmente "SIM"; a
reescrita deve assumir que sim, dado o padrão consistente de bloqueio em todas as telas
examinadas, e validar com o time de negócio antes de decidir se as telas manuais precisam ser
portadas.

**Implicação para a reescrita em Java**: a função `MDM_gravar_dados_CadProd()` (com sua validação
`MDM_valida_CadProd()`) é a especificação mais completa e mais recente das regras de cadastro de
produto — mais do que qualquer tela interativa. É nela que se deve basear o desenho do "Create/Update
Product" do sistema novo.
Fonte: `libintegra.prg:11010` (função), `libintegra.prg:11040-11042` e `libintegra.prg:12856,13062`
(variáveis `cSubstituido`/`cCodSubstituto`/`cForaLinha` populadas a partir da mensagem MQ).

---

## Regras de validação de cadastro (entrada MDM — `MDM_valida_CadProd`)

Função `MDM_valida_CadProd()` (`libintegra.prg:11488`), chamada antes de qualquer gravação. Valida
os campos recebidos na mensagem MQ (tipo `[I]`, ver layout em `libintegra.prg:11340-11419`) e
acumula mensagens de erro com **código numérico de 4 dígitos**, todas retornadas ao MDM (não é
apenas log interno — é o contrato de erro entre sistemas). Lista completa (cada uma é
`cMsgErroValidacao += "NNNN - <mensagem>"` seguida de `lContemErros := .t.`):

| Código | Regra | Fonte |
|---|---|---|
| 0001 | Tipo de operação deve ser `"C"` (criar) ou `"U"` (atualizar) | `libintegra.prg:11498` |
| 0002 | Código da linha obrigatório, exatamente 2 caracteres | `libintegra.prg:11504` |
| 0003 | Código do tipo (subcategoria) obrigatório, até 4 caracteres | `libintegra.prg:11510` |
| 0006 | SKU (`MFAB+MCOD`) obrigatório, até 14 caracteres | `libintegra.prg:11516` |
| 0007 | **EAN obrigatório, exatamente 13 caracteres** | `libintegra.prg:11522` |
| 0008 | Nome do produto obrigatório, até 30 caracteres | `libintegra.prg:11529` |
| 0009 | Código da marca (fabricante) obrigatório, exatamente 2 caracteres | `libintegra.prg:11535` |
| 0010 | Descrição da marca obrigatória, até 20 caracteres | `libintegra.prg:11541` |
| 0011 | Origem obrigatória, 1 caractere, valores `"0".."8"`; e Origem/Nacionalidade obrigatória, valores `"N"`/`"I"` (dois erros distintos reaproveitam o mesmo código "0011") | `libintegra.prg:11547-11555` |
| 0012 | Flag "Substituído" obrigatório, `"S"`/`"N"` | `libintegra.prg:11558` |
| 0013 | Se Substituído="S", produto substituto obrigatório (até 14 chars) | `libintegra.prg:11564` |
| 0015 | Campo "Cores" não pode ser vazio (truncado para 10 chars) | `libintegra.prg:11572` |
| 0016 | Voltagem, até 10 caracteres | `libintegra.prg:11584` |
| 0017 | Código do fornecedor obrigatório, até 7 caracteres | `libintegra.prg:11590` |
| 0018 | Tempo de garantia do fabricante obrigatório, até 3 dígitos | `libintegra.prg:11596` |
| 0019/0020/0023 | Tributação ICMS / IPI / PIS-COFINS obrigatórias, < 100 | `libintegra.prg:11602-11630` |
| 0021 | NCM obrigatório, até 10 caracteres | `libintegra.prg:11614` |
| 0022 | Código do grupo de exceção fiscal obrigatório, até 6 caracteres | `libintegra.prg:11621` |
| 0024-0033 | Dimensões e pesos (altura/largura/profundidade/cubagem/peso, com e sem embalagem) obrigatórios com limites de faixa | `libintegra.prg:11633-11691` |
| 0034 | Flag "usa caixa master" obrigatório `"S"`/`"N"` | `libintegra.prg:11694` |
| 0036/0037 | Unidade de compra / venda obrigatórias, até 2 caracteres | `libintegra.prg:11700-11709` |
| 0038/0039 | Flag "trata validade" e, se `"S"`, dias de validade obrigatórios (>0, ≤3 dígitos) | `libintegra.prg:11712-11735` |
| 0040/0041 | Categoria de seguro / garantia, até 3 caracteres | `libintegra.prg:11738-11747` |
| 0042 | Campo "Características" obrigatório | `libintegra.prg:11750` |
| 0071 | Coeficiente de conversão de unidade, até 5 caracteres | `libintegra.prg:11719` |
| 0072 | Se usa caixa master, ao menos 1 caixa master informada (e vice-versa: se não usa, nenhuma pode ser informada) | `libintegra.prg:11802-11805` |
| 0103 | Flag "Importado sob encomenda" deve ser `"S"`/`"N"` (default `"N"` se vazio) | `libintegra.prg:11757-11762` |
| 0104 | **Regra cruzada**: não pode ser `"Importado sob encomenda"="S"` com Nacionalidade=`"N"` (Nacional) | `libintegra.prg:11766-11769` |
| 0105 | **Regra cruzada**: se "Importado sob encomenda"="S", a alíquota de IPI não pode ser 0 | `libintegra.prg:11772-11775` |
| 0106 | Flag "ICMS-ST Anterior" deve ser `"S"`/`"N"` (default `"N"` se vazio) | `libintegra.prg:11780-11785` |
| 0107 | Código de categoria (motor de serviços), obrigatório, ≤20 chars | `libintegra.prg:11789-11792` |
| 0108 | No máximo 8 caixas master por produto | `libintegra.prg:11798-11800` |
| 0109 | Código de caixa master (GTIN-14) não pode já estar em uso por outro EAN (`TB_CX_MASTER`) | `libintegra.prg:11810-11816` |
| 0110 | Campo "Ativo/Inativo" obrigatório | `libintegra.prg:11822-11825` |

Após a validação, `MDM_gravar_dados_CadProd()` (`libintegra.prg:11838`) executa validações
adicionais de **integridade referencial** que abortam a gravação (não apenas acumulam erro —
`Return .F.` imediato):

- **0067** — produto substituto (`cCodSubstituto`) informado mas não cadastrado em `MAT`
  (`libintegra.prg:12234-12236`).
- **0068** — linha do produto (`cCodigoLinha`) não cadastrada em `ELINHA` (`libintegra.prg:12240-12243`).
- **0069** — tipo de produto (`cCodigoTipo`) não cadastrado em `EPRODUT` (`libintegra.prg:12248-12251`).
- **0070** — tipo de produto exige "captura" (campo descritivo obrigatório, contexto de
  característica técnica) mas não foi enviado (`libintegra.prg:12223-12226`).
- **0100/0101** — categoria de seguro / garantia informadas não cadastradas em `ECATSEG`/`ECATGAR`
  (`libintegra.prg:12271-12279`).
- **0102** — **código EAN já existente vinculado a outro produto** em `ECADBAR` (ver seção EAN
  abaixo) (`libintegra.prg:12284-12289`).

**[INFERÊNCIA]** Os "gaps" na numeração (0004, 0005, 0014, 0035, 0043-0066, 0073, 0076-0099) sugerem
campos de validação que existiam em versões anteriores do layout de mensagem e foram removidos/
comentados ao longo do tempo (ex.: linhas 11724-11729 mostram um bloco de validação do EAN de caixa
master comentado, substituído pela validação por lista em 0072/0108/0109) — não foram encontrados no
código atual, portanto não documentados como regra vigente.

---

## Cadastro de conjuntos/kits (bundle)

Fluxo paralelo em `MDM_gravar_dados_Conjuntos()` (`libintegra.prg:13488`), com validação própria
`MDM_valida_Conjuntos()` (não lida em detalhe — fora do foco EAN/ciclo de vida, mas usa códigos
0074/0075/0081 análogos: linha não cadastrada, tipo não cadastrado, mais de um produto associado a
serviço financeiro no conjunto). Cria/atualiza registro em `MAT` com o SKU do conjunto (`cSKUcj`) e
em `ECADSTRU`/`STRU` (estrutura do kit, fora deste escopo). Nota explícita no código: desde
01/08/2014 **o campo `MFLIN` não é mais tratado pela integração MDM para conjuntos**
(`libintegra.prg:13553-13555`, comentário "Carlos Delfeu - MDM - Nao trataremos mais na
integracao"), idêntico ao que ocorre para produtos simples (`libintegra.prg:12432-12434`). Ou seja,
**"fora de linha" é e sempre foi uma decisão tomada exclusivamente dentro do GAN**, nunca replicada
automaticamente do MDM — ver seção seguinte.

---

## Ciclo de vida do produto

### Campo `MATIVO` (ativo/inativo)

- Gravado pela integração MDM a partir do campo `lAtivo` da mensagem (posição 54 do layout,
  adicionado em `RFS36928`/2019): `mat->mativo := lAtivo = "S"` (`libintegra.prg:12578`), espelhado
  também em `efhprod->HATIVO` (`libintegra.prg:12641`). Campo obrigatório na mensagem (regra 0110).
- Em tela manual de gravação de produto de serviço/garantia (`gan_1.prg`, bloco ~4270-4326, fora do
  MDM: `If !lMdmAtivo ... MAT->MATIVO := .T.`, `gan_1.prg:4310`) — **produtos de serviço criados/
  alterados manualmente são sempre forçados para ativo** (`.T.` hardcoded, comentário "Murozaki -
  23/03/2022"), não há opção de criar um serviço já inativo por essa tela.
- Não foi localizada, no escopo lido, uma tela específica de "inativar produto" fora do fluxo MDM
  (distinto de "fora de linha" — ver abaixo, que é um flag diferente, `MFLIN`). **[INFERÊNCIA]**:
  `MATIVO` e `MFLIN` parecem ser conceitos deliberadamente distintos: `MATIVO` = ativo no cadastro
  master (controlado pelo MDM), `MFLIN` = decisão comercial local do GAN de suspender a venda
  ("fora de linha"), independente do status ativo/inativo do MDM.

### Campos `MFLIN` (fora de linha), `M_OLD` (substituído) e `MNEWCOD` (produto substituto)

**Tela de manutenção**: `Procedure CUST2_10(lProduto)` em `gan_23f.prg:4103` ("RELACAO DE PRODUTOS
FORA DE LINHA" / "RELACAO DE SERVICOS FORA DE LINHA", conforme parâmetro `lProduto`). É a única
rotina do escopo lido que **escreve** esses três campos.

**Listagem/filtro**: mostra produtos onde `!empty(mat->mnewcod) .or. mat->mflin .or. mat->m_old`
(para produtos, filtro em `mat->mfab` fora da lista de códigos de serviço `_servicos+"OU_PE_"`) ou,
para serviços, todo item com `mflin` verdadeiro (`gan_23f.prg:4192-4197`).

**Tecla INS (marcar produto como fora de linha, com ou sem substituto)** — apenas quando
`lProduto` (não se aplica a serviços) e usuário com nível de acesso `_ch>2` (`gan_23f.prg:4250-4329`):
1. Operador digita o código do produto a marcar como fora de linha (`viewseek`/`test_seek` sobre `MAT`
   ordem 1).
2. **Regra de bloqueio**: se o produto já tem `MNEWCOD` preenchido e `MFLIN=.T.`, o sistema recusa
   com o alerta literal **"Produto ja incluso na lista de fora de linha."**
   (`gan_23f.prg:4278-4281`) — não permite reprocessar um produto já fora de linha por essa tela.
3. Se a listagem estiver filtrada por linha específica (`cLinha<>"TT"`) e o produto pertencer a
   outra linha, recusa com **"So sera permitido lancar produtos da linha " + cLinha**
   (`gan_23f.prg:4283-4286`).
4. Operador digita opcionalmente o **código do produto substituto** (`cnewcod`). Se preenchido, o
   sistema valida que o código existe em `MAT` **ou** em `EFHPROD` (ficha de homologação) antes de
   aceitar; senão **"Este codigo nao existe, REDIGITE !!!"** (`gan_23f.prg:4294-4299`).
   Substituto é opcional — pode-se marcar fora de linha sem indicar substituto.
5. Após confirmação (**"Confirma alteracao (S/N) ?"**, `gan_23f.prg:4307`), grava atomicamente:
   `MNEWCOD := cnewcod`, `MFLIN := .T.`, `DTFLIN := Date()` (`gan_23f.prg:4311-4314`). **Nota**:
   esta tela **não** altera `M_OLD` — apenas `MFLIN`/`MNEWCOD`/`DTFLIN`. `M_OLD` só é setado pela
   integração MDM (ver abaixo) ou fica sob responsabilidade de outra rotina não encontrada no
   escopo lido.

**Tecla DEL sobre produto (reverter "fora de linha")** — `gan_23f.prg:4331-4354`:
- Após confirmação (**"Confirma e Eliminacao deste produto?"**), limpa `MNEWCOD := Space(14)`,
  `MFLIN := .F.`, `DTFLIN := ctod('')` (data vazia).
- **Observação de negócio importante**: em seguida verifica `If mat->m_old .or.
  !empty(mat->mnewcod)` — como `mnewcod` acabou de ser limpo, essa condição na prática só é
  verdadeira se `M_OLD` continuar `.T.` (flag não tocado por esta ação). Se assim for, exibe o
  alerta literal **"Este produto sera mantido na listagem^pois nao consta movimentacao!"**
  (`gan_23f.prg:4351-4353`) — ou seja, **um produto com `M_OLD=.T.` continua aparecendo na lista de
  "fora de linha" mesmo depois de `MFLIN` ser revertido**, porque o filtro da listagem
  (`gan_23f.prg:4192`) inclui `mat->m_old` como condição independente de `mat->mflin`.
  **[INFERÊNCIA]**: o comentário "pois nao consta movimentacao" sugere que a intenção original é
  que produtos sem movimentação de estoque/venda usem `M_OLD` como flag de "arquivamento" distinto
  de `MFLIN` ("fora de linha comercial, mas ainda pode ter estoque"), mas isso não está confirmado
  em nenhuma outra rotina do escopo lido.

**Tecla DEL sobre serviço** (`lProduto=.F.`, `gan_23f.prg:4355-4389`): fluxo diferente e mais
agressivo. Após confirmar **"Confirma alterar este servico para FORA DE LINHA ?^Automaticamente
este servico sera' retirado da Tab.Precos."**, seta apenas `mat->mflin := .t.` e `mat->dtflin :=
date()` (não usa `mnewcod` — serviços não têm substituto) e **em seguida efetua `DbDelete()` de
todas as linhas de `FTABPR`** (tabela de preços) para esse SKU, em todas as filiais/empresas
cadastradas em `GANEMP` — ou seja, marcar um serviço como fora de linha **remove imediatamente seu
preço de todas as tabelas de venda**, efeito colateral direto sobre o módulo de precificação
(`gan_23f.prg:4356-4389`).

### Campo `M_OLD` e `MNEWCOD` — via integração MDM

Em `MDM_gravar_dados_CadProd()` (`libintegra.prg:12424-12430`):
```
if cSubstituido = "S"
   mat->m_old := .t.
   mat->mnewcod := cCodSubstituto
else
   mat->m_old := .f.
Endif
```
Ou seja: **o MDM é a origem primária de `M_OLD`/`MNEWCOD`** para produtos simples (campo
"Substituído" da mensagem, validado como obrigatório na regra 0012/0013 acima, com checagem de
existência do substituto na regra 0067). Isso contrasta com `MFLIN`, que — como destacado — o MDM
explicitamente **não** grava mais desde 2014 (comentário em `libintegra.prg:12433-12434`:
`// Carlos Delfeu - MDM - August 01, 2014 - Nao trataremos mais na integracao.`). Ou seja, no
desenho atual:
- **`M_OLD`/`MNEWCOD`** (produto substituído por outro) = decisão do MDM (cadastro corporativo).
- **`MFLIN`/`DTFLIN`** (fora de linha comercial) = decisão local do GAN, tela `CUST2_10`.

Essa divergência de origem é uma fonte provável de inconsistência e **deve ser validada com o time
de negócio antes de unificar o modelo no sistema novo** — não é óbvio que "substituído" (MDM) e
"fora de linha" (GAN) devam continuar sendo dois flags independentes com dois donos diferentes.

### Reativação de produto substituído — `alt_old.prg`

Rotina dedicada e minúscula, cujo próprio cabeçalho documenta o objetivo: **"Reativa codigo de
produto antigo (Flag M_OLD no ECADMAT)"** (`alt_old.prg:12`). Fluxo completo:
1. Bloqueio MDM idêntico ao padrão já descrito (`alt_old.prg:35-38`).
2. Operador digita o código do produto (`viewseek`/`test_seek` sobre `MAT` ordem 1).
3. **Regra**: se o produto já está ativo (`!mat->m_old`), recusa com **"Produto ja esta' ativo !"**
   (`alt_old.prg:39-42`) — não permite reativar um produto que não está marcado como `M_OLD`.
4. Após confirmação (**"Confirma reativacao do produto ? [s/n]"**) e reverificação de que o código
   digitado bate com o registro posicionado (`mat->mfab+mat->mcod==cCod`), grava **apenas**
   `mat->m_old := .F.` (`alt_old.prg:44-48`).
5. **Importante**: esta rotina **não** limpa `MNEWCOD` nem `MFLIN` — reativa exclusivamente o flag
   `M_OLD`. Um produto reativado por aqui pode continuar com `MNEWCOD` apontando para outro SKU e/ou
   `MFLIN=.T.`, permanecendo na listagem de "fora de linha" da tela `CUST2_10` por causa desses
   outros dois campos. **[INFERÊNCIA]**: parece ser uma rotina de contingência/correção pontual
   (nome de variável genérico `tela`, comentário de cabeçalho em formato antigo `$HEADER$`,
   provavelmente pré-MDM), não um fluxo de negócio "oficial" de reversão completa de substituição.

### Efeito de `MFLIN`/`M_OLD`/`MBLOQPE` sobre disponibilidade/estoque/e-commerce

Estes três flags são consultados em conjunto (não isoladamente) em pelo menos 4 pontos de
`libintegra.prg` para decidir se um item **é excluído do feed de estoque enviado ao site/e-commerce**
quando não há saldo:

- `libintegra.prg:6451` e `libintegra.prg:6827`: `If (MAT->MFLIN .OR. MAT->M_OLD .OR.
  MAT->MBLOQPE) .and. ESTOQ->EQTE_ATU <= 0 .and. left(cJust,1)=="N" ... loop` (a menos que exista
  override explícito em `ESTOQSITE`) — um item fora de linha, substituído ou com compra suspensa
  **e sem saldo em estoque** é pulado na geração do arquivo de estoque para o site.
- `libintegra.prg:7228-7230,7272-7276`: mesma regra aplicada ao **item principal de um conjunto/kit**
  (`STRU->SPLANJ`) — se o produto principal do kit está fora de linha/substituído/bloqueado e sem
  estoque, **o conjunto inteiro é omitido do feed** (`lPrincForaLinha`).
- Comentário de código morto em `libintegra.prg:20930` mostra a mesma regra teria sido usada também
  em uma consulta SQL direta contra `ecadstru`/`ecadmat` (comentada, não ativa).

Rótulo de status exportado ao Oracle SCP (planejamento de suprimentos), `scp_item.prg:793`:
```
GLOBAL_C5 := iif(MAT->MBLOQPE,"COMPRA SUSPENSA", iif(MAT->MFLIN,"FORA DE LINHA","EM LINHA"))
```
— confirma a ordem de precedência de negócio entre os dois flags para fins de relatório/BI:
`MBLOQPE` tem prioridade textual sobre `MFLIN` (mas ambos podem estar simultaneamente `.T.`; o
rótulo apenas escolhe qual descrição mostrar primeiro, não há exclusão mútua no dado).

---

## Bloqueio de pedido antecipado (`MBLOQPE`)

Ao contrário de `MFLIN`/`M_OLD`, **`MBLOQPE` não é gravado por nenhuma tela interativa no escopo
lido** — é inteiramente automático, originado do **EDI de disponibilidade do fornecedor**
(`ediimp.prg`, cabeçalho: "Importacao de arquivos de disponibilidade de estoque do fornecedor").

Fluxo (`ediimp.prg:236-421`):
1. Arquivo texto de largura fixa é importado; cada linha tipo `"02"` traz, na posição 26-27, o
   **código de situação do item (`nSitIt`)** informado pelo fornecedor (`ediimp.prg:259`).
2. Esse valor é persistido em `EDIDISP->DSTATUS` (tabela de disponibilidade EDI por produto/filial).
3. Regra de negócio (`ediimp.prg:412-421`, comentário explícito no código **"// Bloquear ou nao as
   vendas no sistema"**):
   ```
   If MAT->( DbSeek(EDIDISP->dCod) )
      If MAT->MBLOQPE <> (EDIDISP->DSTATUS == 2 )     // so altera o status se foi alterado
         MAT->( rec_lock(.t.) )
         MAT->MBLOQPE := (EDIDISP->DSTATUS == 2 )
         MAT->( dbunlock() )
      EndIf
   EndIf
   ```
   Ou seja: **`MBLOQPE` (bloqueio de pedido antecipado / "compra suspensa") é ligado automaticamente
   sempre que o fornecedor reporta o item com status de disponibilidade = 2** (código numérico sem
   glosário textual encontrado no arquivo — **[INFERÊNCIA]**: por analogia ao rótulo "COMPRA
   SUSPENSA" usado em `scp_item.prg:793`, o status 2 provavelmente significa "fornecedor sem
   previsão/estoque para atender pedidos", mas o significado exato de `DSTATUS` 0/1/2/outros
   precisa ser confirmado com o time de negócio ou localizando o layout do arquivo EDI do
   fornecedor — não encontrado no escopo lido). O bloqueio é **desligado automaticamente** assim que
   o fornecedor volta a reportar status diferente de 2 (é uma sincronização idempotente por
   diferença, não um "set and forget").
4. Consequência de negócio já documentada acima: `MBLOQPE=.T.` faz o produto ser tratado, junto com
   `MFLIN`/`M_OLD`, como candidato a exclusão do feed de estoque do site quando sem saldo
   (`libintegra.prg:6451` etc.) e é rotulado "COMPRA SUSPENSA" nos exports de planejamento
   (`scp_item.prg:793`).

**Pergunta em aberto para validação humana**: não foi encontrada, no escopo lido, nenhuma tela onde
um operador humano possa ligar/desligar `MBLOQPE` manualmente — parece ser 100% dirigido pelo EDI de
fornecedor. Se existir uma tela manual de bloqueio de compra em outro arquivo fora do escopo desta
tarefa, ela não foi coberta aqui.

---

## EAN / Código de Barras

O domínio de EAN é modelado em duas tabelas que se espelham parcialmente e têm papéis distintos:

- **`ECADBAR`** — cadastro "operacional" de código de barras: liga um EAN (`CODBAR`, ordem 1) a um
  produto (`CODGAN`, ordem 2). Tem também `CODBARFS` (ordem 3) — **EAN interno Fast Shop**, sempre
  com prefixo fixo `"78999999"` (ver `gera_ean()` abaixo) — e `CVALID` (flag de validação),
  `CUSER`, e (RFS13556) `CTIPO`/`CBARRA`/`CREETIQ` (tipo de código de barras físico, código de barra
  bruto e necessidade de reetiquetagem). Fonte de campos: `ganlib2.prg:8002-8280` (função
  `cadcodbar`) e `libintegra.prg:12281-12304`.
- **`EPREEAN`** — cadastro de "pré-validação"/homologação de EAN, com histórico de EAN da ficha de
  homologação (`PEANFH`/`PDTFH`/`PUSERFH`) separado do EAN coletado fisicamente pelo operador
  (`PEANCLT`/`PDTCLT`/`PUSERCLT`), flags `PVALID` (produto/EAN validado) e `PVLEMB` (embalagem
  validada, `"S"`/`"N"`), `PDIVERG` (código de divergência 0-3, ver abaixo), e (RFS13556)
  `PTIPO`/`PBARRA`/`PREETIQ`. Chave por `PCOD` = `MFAB+MCOD`. Fonte: `ean_coleta.prg` (uso
  extensivo) e `libintegra.prg:12307-12330`.

### Algoritmo de validação de dígito verificador

Três funções coexistem em `ganlib1.prg`, todas variantes do cálculo padrão EAN/UPC módulo 10:

- **`digean(vx_cod)`** (`ganlib1.prg:7367-7385`) — calculado com multiplicador ×3 nas posições
  **pares**. **Achado de bug conhecido e documentado no próprio código**: a função `digean2`
  (abaixo) tem um comentário explícito do autor dizendo **"a funcao DIGEAN esta errada!
  multiplicando os pares."** (`ganlib1.prg:7388`) — ou seja, o próprio time de desenvolvimento
  (RFS13556) considerou `digean()` incorreta e criou uma segunda função corrigida, mas **não
  removeu nem corrigiu `digean()`**, que continua sendo chamada em `vdean2()` (usada por
  `ean_coleta.prg`) como uma das duas alternativas aceitas de dígito verificador válido — na
  prática, `vdean2()` aceita o dígito se bater com `digean()` OU com `dvUPC()`, então o bug de
  `digean()` é mascarado nesse ponto específico apenas se o dígito calculado por ela acidentalmente
  coincidir com o padrão real do fornecedor, o que não é garantido.
  **Recomendação para a reescrita**: usar o algoritmo EAN-13 padrão (multiplicador ×3 nas posições
  ímpares contadas da direita) — implementado corretamente em `digean2`, não em `digean`. **Este
  ponto exige validação humana antes de virar código**, pois determina se dados históricos
  validados por `digean()` seriam rejeitados por uma implementação "correta".
- **`digean2(vx_cod)`** (`ganlib1.prg:7388-7412`) — versão corrigida (RFS13556): multiplicador ×3 nas
  posições ímpares quando o código tem 11 ou 13 caracteres (EAN-12/EAN-14), e nas posições pares
  caso contrário. É a função usada pela validação mais recente `validaEAN()` (`ganlib1.prg:73864`,
  ver abaixo) e por `cadcodbar()` para o campo `CODBARFS`.
- **`dvUPC(codi)`** (`ganlib1.prg:7417-7448`) — dígito verificador padrão UPC (módulo 10, soma
  posições ímpares ×3 + posições pares, sobre 11 dígitos).

**`vdean2(cCodean, cCod)`** (`ganlib1.prg:7316-7326`), usada em `ean_coleta.prg:375` como `Valid` do
campo de EAN coletado fisicamente: rejeita (`lFalha=.T.`) se o dígito verificador não bate **nem**
com `digean()` **nem** com `dvUPC()`, OU se o código tem menos de 13 caracteres, OU se é
`"0000000000000"` (treze zeros). Não há mensagem de erro textual própria — a rejeição apenas impede
o `READ` de sair do campo (comportamento padrão `xHarbour @...GET...VALID`).

**`vdean(...)`** (não citada acima por nome exato, mas função irmã em `ganlib1.prg:7291-7312`, mesmo
bloco): variante que **permite bypass** da validação de dígito/tamanho se o usuário estiver
autorizado pela régua `_cod_ean`/`_cod_ean2` ou tiver acesso especial `_ass_inv`
(`RetAcess("_ass_inv", SEN_NOME)`) — ou seja, **existe um mecanismo de exceção por usuário
autorizado** para cadastrar EAN fora do padrão. **[INFERÊNCIA]**: função de nome truncado no grep,
não citada por nome completo no trecho lido; comportamento inferido do corpo de código
imediatamente anterior a `vdean2` no mesmo arquivo.

**Geração de EAN interno Fast Shop** — `gera_ean()` (`ganlib1.prg:7357-7363`):
```
pEAN = "78999999" + StrZero(PegaID("EAN"), 4)
pEAN = pEAN + digean(pEAN)
```
Gera um EAN de 13 dígitos com prefixo fixo `"78999999"` + sequencial de 4 dígitos (gerador de ID
`PegaID("EAN")`, mecanismo de sequência não investigado neste escopo) + dígito verificador
calculado por `digean()` (a versão **não corrigida** — inconsistência interna: o gerador usa a
função "errada" enquanto o validador mais novo `validaEAN()` usa a "corrigida" `digean2()` para
conferir esse mesmo dígito; **potencial de EANs internos gerados por `gera_ean()` que falhem
validação por `validaEAN()` — precisa ser confirmado empiricamente antes da reescrita**).

### Duplicidade de EAN — regra central

A regra de negócio "um EAN pertence a no máximo um produto" é implementada de forma consistente em
**três pontos independentes do código**, com pequenas variações:

1. **`ean_coleta.prg`, função `fValidEan`** (interativa, coleta física por operador — ver fluxo
   completo na seção seguinte): ao validar um EAN físico coletado, verifica primeiro por EAN
   (`ECadBar` ordem 1) e depois por produto (`ECadBar` ordem 2), tratando 3 cenários de divergência
   distintos (`PDIVERG` 1/2/3).
2. **`ganlib2.prg`, função `cadcodbar`** (tela manual "CADASTRO DE CODIGOS DE BARRAS"): antes de
   gravar uma alteração ou inclusão, verifica em sequência — produto já cadastrado com outro EAN
   (`set order to 2`, busca por `CODGAN`) → **"Produto ja' cadastrado!"**; EAN físico já usado por
   outro produto (`set order to 1`, busca por `CODBAR`) → **"Codigo de Barras ja' utilizado em
   outro produto!"**; EAN Fast Shop já usado por outro produto (`set order to 3`, busca por
   `CODBARFS`) → **"Codigo de Barras Fast Shop ja' utilizado em outro produto!"**
   (`ganlib2.prg:8134-8149` para alteração, `ganlib2.prg:8246-8260` para inclusão nova). As três
   mensagens usam o padrão `... " ^ ^"+CODGAN` (exibe o código do produto conflitante).
3. **`ganlib1.prg`, função `validaEAN`** (usada por outras telas de cadastro/ficha de homologação,
   RFS13556): rejeita com **"Codigo EAN-13 ja utilizado pelo produto " + CODGAN + " !!^Favor gerar
   um novo EAN-13!"** se o EAN já existe em `ECADBAR` (ordem 1), ou mensagem equivalente citando
   `EPREEAN->PCOD` se já existe em `EPREEAN` (ordem 2) mas ainda não em `ECADBAR`
   (`ganlib1.prg:73906-73915`). Também valida que o EAN tem exatamente 13 dígitos (senão
   **"Codigo informado é um codigo UPC-12! Favor gerar um codigo EAN-13!"** se tiver 12, ou
   **"Codigo EAN invalido !!"** para outros tamanhos) e que o dígito verificador bate com
   `digean2()` (senão **"Codigo EAN-13 invalido !!"**).
4. **`libintegra.prg` (MDM), `MDM_gravar_dados_CadProd`**: erro **"0102 - Codigo EAN ja existente
   para outro produto"** se o SKU recebido não está em `ECADBAR` (ordem 2, por `CODGAN`) **e** o EAN
   recebido já está em `ECADBAR` (ordem 1, por `CODBAR`) vinculado a outro SKU
   (`libintegra.prg:12284-12289`) — aborta a gravação inteira da mensagem MDM.

**Regra de negócio consolidada**: a checagem de duplicidade nunca é feita apenas por EAN nem apenas
por produto — sempre pelas **duas direções** (existe EAN para outro produto? existe outro EAN já
para este produto?), porque a tabela permite teoricamente um produto sem EAN e um EAN sem produto
até o momento da vinculação.

### `cad_codbar.prg` — menu de entrada

Arquivo muito pequeno (73 linhas), é apenas um **menu shell** com duas opções (`cad_codbar.prg:18-28`):
1. **"Codigo Barras"** → chama `cadcodbar()`, que está definida em `ganlib2.prg:8002` (não no
   próprio `cad_codbar.prg` — a função é resolvida em tempo de link/`SET PROCEDURE`). Esta é a tela
   completa de manutenção de `ECADBAR` descrita acima.
2. **"Cancelar Valid"** → chama a função local `ElimPreValid()` (`cad_codbar.prg:33-73`): solicita o
   código do produto (14 posições), confirma (**"Confirma o cancelamento do Valid?"**) e, se
   confirmado, **desliga (`.F.`) tanto `ECADBAR->CVALID` quanto `EPREEAN->PVALID`** para aquele
   produto — ou seja, é a rotina de **estorno/cancelamento manual de uma validação de EAN já feita**,
   sem excluir os registros. Não há validação de permissão adicional além do menu principal do GAN;
   não bloqueia por `lMdmAtivo` (diferente de outras rotinas do mesmo domínio — **possível lacuna
   de controle, já que outras telas de EAN estão bloqueadas quando o MDM está ativo, mas esta
   não**; **[INFERÊNCIA]**, vale confirmar se é intencional).

### `ean_coleta.prg` — coleta e validação de EAN físico (fluxo principal)

Tela interativa de maior granularidade do domínio, "Coleta EAN Fisico". Fluxo (`ean_coleta.prg`
função principal, mais função auxiliar `fValidEan`):

**Entrada de produto** (`ean_coleta.prg:132-191`): operador digita o código do produto; validação
exige que o produto exista em `MAT` **e que `mat->mtip=="P"`** (`ean_coleta.prg:139`) — ou seja,
**esta tela só trata produtos simples ("P"), não conjuntos/kits ("A")**. Se o produto não tiver
registro em `EPREEAN`, cria um novo (via SQL direto se a tabela já estiver migrada para Oracle,
`lOracleEpreean`, ou via `DbAppend()` no DBF legado) com todos os campos zerados/vazios
(`ean_coleta.prg:156-181`).

**Captura de dimensões da embalagem** (`ean_coleta.prg:394-411`, dentro de `fValidEan`): a cada
validação de EAN, o operador também informa/confirma altura, largura, profundidade, cubagem e peso
**com embalagem** (`MALT2`/`MLARG2`/`MPROF2`/`MPESO2` em `MAT`, `HCUB2`/`HPESO2` em `EFHPROD`,
`TALT2`/`TLARG2`/`TPROF2` em `ECARACT`) e um flag "Valida Embalagem" (`vpvlemb`, `"S"`/`"N"`). A
cubagem é recalculada automaticamente por `fCalcCub()` (`ean_coleta.prg:977-990`):
`nhcub2 = (altura/1000) * (largura/1000) * (profundidade/1000)`, com **piso mínimo de 0.0001**
quando o resultado é positivo mas menor que isso — comentário explícito: **"regra de negocio luiz
gustavo 20110420"** (`ean_coleta.prg:988`). Toda alteração de dimensão é registrada via
`fLogEanColeta()` (log de auditoria campo a campo, com valor antigo/novo — chamada dezenas de vezes
ao longo da função, não detalhado aqui por ser genérico).

**Autorização de validação de embalagem por filial**: a alteração do flag `PVLEMB` só é aceita se o
usuário está na lista da régua `_VALIDA_LOG_DIMENSAO` (`lValLogDim`) **e** a filial corrente é
`"63"` ou `"05"` (`ean_coleta.prg:578`, comentário `"ALTERACAO MANUAL - RFS35636 - EDUOS - CD05"`).
Fora dessas condições: se o usuário não tem a autorização geral, mensagem **"Usuario sem
autorizacao para validar embalagem."** (`ean_coleta.prg:608`); se tem a autorização mas está fora
das filiais permitidas, mensagem **"Usuario sem autorizacao para validar embalagem (filial)."**
(`ean_coleta.prg:613`). Se a embalagem já estava validada (`PVLEMB=="S"`), a alteração é recusada
com **"Embalagem ja validada, nao pode ser alterada."** (`ean_coleta.prg:582`) — **validação de
embalagem é irreversível por esta tela** (mas pode ser desfeita via `cad_codbar.prg` →
`ElimPreValid`, que zera `PVALID` mas não `PVLEMB` — **[INFERÊNCIA]**, não foi encontrado nenhum
ponto que reverta `PVLEMB` de `"S"` para `"N"`). Sucesso: **"Embalagem validada com sucesso"**
(`ean_coleta.prg:601`).

**Máquina de estados da validação do EAN** (`ean_coleta.prg:616-834`, dentro de `fValidEan`) — o
núcleo de negócio do arquivo:

1. **Se o EAN da ficha de homologação (`PEANFH`) diverge do EAN coletado fisicamente (`PEANCLT`)**:
   seta `PDIVERG := 1` (mensagem de referência: **"EANFH divergente EAN fisico coletado"**,
   `ean_coleta.prg:66,616-624`). Fica pendente de resolução manual — **não** valida o produto.
2. **Se os dois EANs coincidem**, busca o EAN em `ECADBAR` (ordem 1, por `CODBAR`):
   - **Encontrado, e o produto vinculado é o mesmo (`ECadBar->codgan==EpreEan->pcod`)**: se ainda
     não validado (`!ECadBar->cvalid`), marca `ECadBar->cvalid := .T.` (apenas se `lValLogDim`) e
     grava `cuser`; em qualquer caso, zera `PDIVERG := 0` e marca `EpreEan->pvalid := .T.`
     (`ean_coleta.prg:628-670`).
   - **Encontrado, mas vinculado a outro produto**:
     - Se esse outro vínculo já está validado (`ECadBar->cvalid`): **conflito não resolvido
       automaticamente** — `PDIVERG := 2` (**"EAN validado no ECADBAR c/outro produto"**)
       (`ean_coleta.prg:673-681`).
     - Se **não** está validado: o sistema **rouba o vínculo** — atualiza `ECadBar->codgan` para o
       produto atual, marca `cvalid` (se autorizado), zera `PDIVERG`, valida `EpreEan->pvalid`
       (`ean_coleta.prg:682-725`). **Ou seja, um vínculo EAN→produto não validado pode ser
       silenciosamente reatribuído a outro produto durante a coleta física, sem confirmação
       explícita adicional além do fluxo normal de tela.**
   - **Não encontrado em `ECADBAR` por EAN**, busca por produto (ordem 2, por `CODGAN`):
     - **Encontrado (produto já tem outro EAN cadastrado) e já validado**: conflito —
       `PDIVERG := 3` (**"Produto ja existe em ECADBAR com EAN validado"**)
       (`ean_coleta.prg:729-739`).
     - **Encontrado mas não validado**: atualiza `ECadBar->codbar` para o novo EAN físico coletado,
       valida (se autorizado), zera `PDIVERG`, valida `EpreEan->pvalid`
       (`ean_coleta.prg:740-785`).
     - **Não encontrado de forma alguma** (nem por EAN, nem por produto): cria novo registro em
       `ECADBAR` (`Add_Rec`), grava `CODBAR`/`CODGAN`/`CUSER`, valida (se autorizado), zera
       `PDIVERG`, valida `EpreEan->pvalid` (`ean_coleta.prg:786-832`).

   Em todos os ramos acima, **o campo `EpreEan->pvalid` é marcado `.T.` incondicionalmente**
   (independente de `lValLogDim`), mas o campo `ECadBar->cvalid` só é marcado `.T.` **se o usuário
   tiver a autorização `lValLogDim`** — ou seja, **existem dois níveis de "validado" desacoplados**:
   validação do vínculo produto↔EAN (`EPREEAN.PVALID`, liberado a qualquer operador da tela) versus
   validação/homologação formal do cadastro de código de barras (`ECADBAR.CVALID`, restrita a
   usuários autorizados). **Ponto que merece confirmação com o time de negócio antes da
   reimplementação**, pois a assimetria de gate entre os dois flags não é intuitiva.

**Notificação por e-mail**: sempre que alguma alteração relevante ocorre (`lEmail`), o produto é
adicionado a um relatório de e-mail (`fEnviaEmail_ean`, `ean_coleta.prg:859-923`) enviado ao grupo
`.CADASTRO` (produção) ou `.TESTE_LOG` (homologação) mais uma lista fixa de destinatários hardcoded
por e-mail (`ean_coleta.prg:893-905`) — **lista de e-mails hardcoded no código-fonte**, não
parametrizada; qualquer mudança de responsáveis exige alteração de código.
**[INFERÊNCIA/achado a sinalizar]**: prática de manutenção frágil, deve virar configuração no
sistema novo.

---

## Pontos que exigem validação humana antes de reimplementação em Java

1. **Semântica exata de `EDIDISP->DSTATUS`** (`ediimp.prg:259,416`): só se confirmou que
   `DSTATUS==2` liga `MBLOQPE`; o significado dos demais valores (0, 1, outros) e o layout completo
   do arquivo EDI do fornecedor não foram localizados no escopo lido.
2. **`digean()` vs `digean2()`**: qual algoritmo de dígito verificador EAN é o "correto" a portar —
   o próprio código já sinaliza `digean()` como incorreto, mas `gera_ean()` (geração de EAN interno)
   ainda depende dela. Decidir se o sistema novo deve gerar/validar por `digean2()` uniformemente, e
   como lidar com EANs internos já emitidos por `gera_ean()` que porventura não validem sob
   `digean2()`.
3. **Relação entre `M_OLD`/`MNEWCOD` (origem MDM) e `MFLIN`/`DTFLIN` (origem GAN, tela `CUST2_10`)**:
   confirmar se devem permanecer dois flags de ciclo de vida distintos com dois "donos" de sistema
   diferentes, ou se devem ser unificados no modelo novo.
4. **`cad_codbar.prg → ElimPreValid()` não verifica `_MDMATIVO`**, diferente de todas as outras
   rotinas do mesmo domínio (`ean_coleta.prg`, `alt_old.prg`) — confirmar se é lacuna ou
   intencional.
5. **Assimetria de autorização entre `EPREEAN.PVALID` (sem gate) e `ECADBAR.CVALID` (gate
   `_VALIDA_LOG_DIMENSAO` + filial 63/05)** em `ean_coleta.prg` — confirmar regra de negócio
   pretendida para o sistema novo (parece haver dois "papéis" — operador de coleta vs. auditor de
   qualidade — que hoje coexistem de forma implícita).
6. **Lista de e-mails hardcoded** em `ean_coleta.prg:893-905` — deve virar parametrização, não é uma
   regra de negócio a preservar literalmente.
7. **Confirmar se `_MDMATIVO` está atualmente ligado em produção** — determina se as telas manuais
   documentadas aqui (`cad_codbar.prg`, `ean_coleta.prg`, `alt_old.prg`) ainda são caminho de
   escrita ativo ou apenas fallback histórico, o que muda a prioridade de portá-las integralmente
   versus portar apenas o fluxo MDM.
