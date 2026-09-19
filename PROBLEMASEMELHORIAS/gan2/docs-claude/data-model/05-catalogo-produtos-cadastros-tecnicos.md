# Domínio: Catálogo de Produtos e Cadastros Técnicos

> Documento reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do sistema GAN
> (retail Fast Shop), rodando em AIX com banco Oracle. Não existe DDL centralizado — a estrutura
> abaixo foi inferida a partir do uso real (`ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, comentários no
> código, `INDEX ON`/`SEEK` locais e SQL embutido via `Query()`). O arquivo consolidado de análises
> técnicas validadas em produção (`docs-claude/appendix/_consolidado_analises_legadas.md`) foi
> consultado antes de cada inferência; ele contém apenas referências pontuais e indiretas às tabelas
> deste domínio (principalmente `MAT` e `FROMNOM`, citadas de passagem em análises de outros domínios
> — fiscal/logística), portanto quase todo o conteúdo abaixo foi reconstruído diretamente do código.
> Campos/estruturas sem confirmação direta estão marcados `[INFERÊNCIA]`.
>
> Escopo: **EPRODUT, PRODSERV, ELINHA, EREDV, EREDZECF, ECIDENT, MAT, FCADTAB, FCADCEL, TERRALIB,
> TERRAINHD, FROMNOM, FROMPRE, DETENT, DETENTLIB, EPREEAN, FICM_EXC, FICM_DTGRP**.
>
> Observação de escopo: nem todas as tabelas abaixo são, em essência, "catálogo de produto" — o
> agrupamento é o definido pela tarefa. `MAT`, `EPRODUT`, `PRODSERV`, `ELINHA` e `EPREEAN` são
> efetivamente cadastro/classificação de produto. `FICM_EXC`/`FICM_DTGRP` são regras fiscais de ICMS
> associadas a produto/linha. `FCADCEL` é catálogo de planos de celular (produto de serviço vendido em
> loja). `FCADTAB` é cadastro de tabelas de preço/venda. `EREDV`, `DETENT`, `DETENTLIB`, `FROMNOM`,
> `FROMPRE` são tabelas operacionais de entrada/logística/romaneio que referenciam produto por campo,
> mas não são cadastro técnico em si — documentadas aqui por terem sido atribuídas a este domínio.
> `ECIDENT` é parametrização de prazo/corte de entrega por cidade destino. `TERRALIB`/`TERRAINHD` são
> tabelas de pedidos de e-commerce/hotsite/marketplace (histórico do portal "Terra") — nome do domínio
> não corresponde ao conteúdo real, mas documentadas conforme atribuição.

---

## MAT

**Propósito de negócio:** Cadastro central de produtos/materiais (SKUs) do sistema GAN. É a tabela
mais referenciada de todo o código-fonte (309 arquivos `.prg` na raiz acessam `MAT->`). Cada registro
representa um item comercializável (produto, serviço, kit/conjunto) identificado pela combinação
fabricante+código. Contém dados cadastrais (descrição, linha, unidade), dimensões/peso para cálculo de
cubagem/frete, custos de reposição (várias variantes: presente, retido, bônus, AVP), impostos de
compra (ICMS/IPI), sinalizadores de status (ativo, fora de linha, bloqueado) e vínculos com garantia
estendida/seguro. O nome físico da tabela no Oracle é **`ECADMAT`** (confirmado por comentários de
migração `RFS36907` e pela variável `cAliasMat := "MAT" // ... ECADMAT`); `MAT` é o alias xHarbour.

**Prefixo de campos:** `M` (predominante); um pequeno grupo de campos usa prefixo `H` (dados espelhados
da ficha de fábrica `EFHPROD`/`HREGERE`) e outro grupo usa prefixo `T` (dimensões técnicas, espelhadas
de `ECARACT`). Há também `SR_RECNO` (coluna técnica de controle da migração Oracle, presente em várias
tabelas do projeto de migração RFS36907) e `SKU` (campo avulso, ver observações).

**Chave de consulta / índice principal:**
- Ordem 1 (a mais usada, dezenas de rotinas): `MFAB + MCOD` — confirmado por comentário explícito em
  `gan_23f.prg` (`Index on MPROD+MFAB+MCOD to (cTempMat)` — nota: neste índice temporário local
  específico a ordem é MPROD+MFAB+MCOD, mas o índice principal do alias `MAT` é `MFAB+MCOD`, visto em
  `cpmail_pe.prg`/`extrai_cad.prg`: `index on mfab + mcod to (cTempMat)`) e pelo padrão universal de
  `DbSeek(PADR(cProduto,14))`/`DbSeek(cCodProd)` com string de 14 caracteres (MFAB=2 + MCOD=12).
- Ordem 2: `MLINHA + MFAB + MCOD` — confirmado por comentário em `ganlib3.prg:8957`
  (`mat->(DbSetOrder(2))  // mlinha+mfab+mcod`).
- Ordem 3: `MPROD` — confirmado por comentário em `ganlib3.prg:8961` (`mat->(DbSetOrder(3))  // mprod`).
  `MPROD` aqui é um código curto de **tipo/família de produto** (ex.: "GX", "GB" — não confundir com
  SKU), usado para agrupar garantias/serviços e para vínculo com `EPRODUT.PCOD`.
- Vínculo de negócio: `SKU` = `MFAB+MCOD` (concatenado, 14 posições) — usado em telas/relatórios como
  "código do produto".

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| MFAB | CHAR(2) | não | Código do fabricante — 1ª parte da chave primária | gan_23f.prg, cpmail_pe.prg |
| MCOD | CHAR(12) | não | Código do produto dentro do fabricante — 2ª parte da chave primária | gan_23f.prg, cpmail_pe.prg |
| SKU | CHAR(14) | sim | Espelho/atalho de `MFAB+MCOD` usado em algumas integrações (`Query EDICPG Where GCOD = mat->sku`) | extdados.prg [INFERÊNCIA] |
| MPROD | CHAR(2) | sim | Código de tipo/família de produto (ex. "GX"=garantia, "GB"=serviço) — usado como ordem 3 e vínculo com `EPRODUT.PCOD`/`ELINHA` | ganlib3.prg, ganlib6.prg |
| MLINHA | CHAR(2) | sim | Código da linha de produto — FK para `ELINHA.NCOD` | gan_23f.prg, ganlib6.prg |
| MDESC | CHAR(~53) | sim | Descrição do produto | uso massivo em ~150+ trechos; largura observada em grava() posicional (`padr(mat->mdesc,53)`) |
| MTIP | CHAR(1) | sim | Tipo de item: "P"=produto simples, "A"=conjunto/kit (agrupador) | gan_1.prg, ganlib2.prg |
| MBUNDLE | LOGICAL | sim | `.T.` = produto é bundle/kit (usado junto com `MTIP="A"`) | gan_1.prg [INFERÊNCIA] |
| MATIVO | LOGICAL | sim | `.T.` = produto ativo; `.F.` = inativo | ganlib2.prg, ganlib4.prg |
| MFLIN | LOGICAL | sim | `.T.` = produto "fora de linha" (descontinuado) | dezenas de rotinas (gan_23f.prg, ganlib2.prg) |
| M_OLD | LOGICAL | sim | `.T.` = produto antigo/substituído (usado junto com `MFLIN`/`MNEWCOD` para bloqueio de estoque) | ganlib2.prg [INFERÊNCIA] |
| MNEWCOD | CHAR(14) | sim | Código do produto substituto (quando o item foi descontinuado) | ganlib2.prg |
| MBLOQPE | LOGICAL | sim | `.T.` = bloqueio de pedido antecipado / compra suspensa | ganlib2.prg, gan_23f.prg |
| MEMBL_COMP | NUMBER | sim | Indicador/flag de "embalagem composta" (valor 1 observado) | ganlib2.prg [INFERÊNCIA] |
| MUNV | CHAR(2) | sim | Unidade de venda (ex. "PC") | uso massivo |
| MUNC | CHAR(2) | sim | Unidade de compra (ex. "PC") | uso massivo |
| MUNCONV | NUMBER | sim | Fator de conversão entre unidade de compra e venda (qtde por embalagem) | ganlib2.prg |
| MALT | NUMBER | sim | Altura da embalagem 1 (mm, usado em cálculo de cubagem ÷1000 para m) | ganlib2.prg, cálculo de cubagem |
| MLARG | NUMBER | sim | Largura da embalagem 1 (mm) | idem |
| MPROF | NUMBER | sim | Profundidade da embalagem 1 (mm) | idem |
| MALT2 | NUMBER | sim | Altura da embalagem 2 (mm) — usada em cálculo alternativo de cubagem (paletização) | ganlib2.prg |
| MLARG2 | NUMBER | sim | Largura da embalagem 2 (mm) | idem |
| MPROF2 | NUMBER | sim | Profundidade da embalagem 2 (mm) | idem |
| MPESO | NUMBER | sim | Peso bruto (kg) | uso massivo |
| MPESO2 | NUMBER | sim | Peso — variante 2 (embalagem 2) | ganlib2.prg |
| MPESOFT | NUMBER | sim | Peso — variante adicional (unidade/contexto não confirmado) | [INFERÊNCIA] |
| MC3 | NUMBER | sim | Cubagem unitária (m³) usada em cálculo `reqte*mat->MC3` | gan_1.prg, ganlib2.prg |
| MCUB | NUMBER | sim | Cubagem (redundante/alternativa a `MC3`, `(ROUND(mat->mcub,2)*qte)`) | ganlib2.prg [INFERÊNCIA] |
| TALT | NUMBER(7,1) | sim | Altura "técnica" do produto (espelho de `ECARACT.TALT`) | ganlib2.prg |
| TLARG | NUMBER(7,2) | sim | Largura "técnica" do produto (espelho de `ECARACT.TLARG`) | ganlib2.prg |
| TPROF | NUMBER(7,2) | sim | Profundidade "técnica" do produto (espelho de `ECARACT.TPROF`) | ganlib2.prg |
| TALT2 | NUMBER(7,1) | sim | Altura técnica — variante 2 | ganlib2.prg |
| TLARG2 | NUMBER(7,2) | sim | Largura técnica — variante 2 | ganlib2.prg |
| TPROF2 | NUMBER(7,2) | sim | Profundidade técnica — variante 2 | ganlib2.prg |
| MRUAOP1 | CHAR | sim | Rua de operação/armazenagem 1 (CD) | ganlib6.prg |
| MBOXOP1 | CHAR(2) | sim | Box/posição de operação 1 | ganlib6.prg |
| MRUAOP2 | CHAR | sim | Rua de operação/armazenagem 2 | ganlib6.prg |
| MBOXOP2 | CHAR(2) | sim | Box/posição de operação 2 | ganlib6.prg |
| MEST_MIN | NUMBER | sim | Estoque mínimo | uso em conferência de parâmetros de estoque |
| MEST_MAX | NUMBER | sim | Estoque máximo | idem |
| MLEADTIME | NUMBER | sim | Lead time de reposição (dias; default observado = 5) | [INFERÊNCIA] |
| MTIME_ENTR | CHAR/NUMBER | sim | Tempo de entrega (usado em tag "Road Show"/leitura de disponibilidade) | [INFERÊNCIA] |
| MPORT_MIN | NUMBER | sim | Quantidade/percentual mínimo relacionado a "porta" (contexto não plenamente confirmado) | [INFERÊNCIA] |
| MIDROUTE | CHAR | sim | Identificador de rota do produto (usado em tag "Road Show") | [INFERÊNCIA] |
| MDIR_AUX | CHAR(1) | sim | Direção auxiliar — valor observado sempre "V" (Vendas?) | ganlib2.prg [INFERÊNCIA] |
| MREPS | NUMBER | sim | Custo de reposição principal | uso massivo em pricing/custo |
| MVPREP | NUMBER | sim | Valor de reposição "presente" (custo atual de reposição) | uso massivo |
| MVPREP_AVP | NUMBER | sim | Valor de reposição — variante AVP ("à vista/prazo" — usado em cálculo de juros) | ecreposuf, integrações de custo |
| MRT_ANT | NUMBER | sim | Custo retido anterior | uso massivo em apuração de margem |
| MRT_ATU | NUMBER | sim | Custo retido atual | idem |
| MUPCOMP | NUMBER | sim | Último preço de compra | idem |
| MVPCOMP | NUMBER | sim | Valor/preço de compra (variante — possivelmente "à vista") | idem |
| MCR_BNF | NUMBER | sim | Custo de reposição "bonificado" (recebe valor de `MREPS`/`ECREPOS.RCR_BNF`) | ganlib3.prg |
| MCRAVP_BNF | NUMBER | sim | Custo de reposição bonificado — variante AVP | ganlib3.prg |
| MCRJUR_BNF | NUMBER | sim | Custo de reposição bonificado com juros | ganlib3.prg |
| MSUG | NUMBER | sim | Preço de venda sugerido | uso em precificação |
| MTABFOR | NUMBER | sim | Valor/índice de tabela de fornecedor (referência de preço; default 1) | uso massivo em precificação |
| MCSTORIG | CHAR(1-2) | sim | Código de situação tributária de origem (CST) | ganlib2.prg |
| MORIG | CHAR(1) | sim | Origem da mercadoria: "I"=Importado, "N"=Nacional — usado para montar CST (`IF(MORIG='I',2,0)`) | uso massivo em cálculo fiscal |
| MICM | NUMBER | sim | Alíquota de ICMS de compra do produto (%) | ganlib2.prg |
| MIPI | NUMBER | sim | Alíquota de IPI do produto (%) | uso massivo em cálculo fiscal |
| MMAL_ICM | NUMBER | sim | Alíquota/percentual de ICMS de venda ("margem" ICMS) — valor sentinela `99.99` observado | ganlib2.prg |
| MPOSFIS | CHAR | sim | Código de posição fiscal | ganlib2.prg |
| MCAT | CHAR | sim | Código de categoria do produto — FK `ECATEG` | ganlib2.prg |
| MCARACT | CHAR | sim | Código de característica técnica — usado em `SEEK` e SQL `WHERE TCOD = ?` | ganlib2.prg |
| MCODEXC | NUMBER(6) | sim | Código de exceção (contexto de linha/classificação fiscal) | [INFERÊNCIA] |
| MPRDPRINC | CHAR(1) "S"/"N" | sim | `"S"` = produto é o "produto principal" de um conjunto/kit | ganlib2.prg |
| MTPCLAS | CHAR | sim | Tipo de classificação (usado em `SEEK mat->mtpclas`) | [INFERÊNCIA] |
| MPPB | NUMBER | sim | PPB — Processo Produtivo Básico (recebido de `EFHPROD->HPPB`) | ganlib2.prg |
| MGI | CHAR(1) "S"/"*" | sim | Indicador "GI" (sinalizador especial em fluxo de API/pedido) | [INFERÊNCIA] |
| MGY | CHAR(1) "S" | sim | Indicador de produto com garantia estendida (GY) associada | ganlib1.prg |
| MGYTIPO | CHAR(2) | sim | Tipo/plano de garantia estendida facultativa associado ao produto | ganlib2.prg |
| MVIGENCGY | NUMBER | sim | Vigência da garantia estendida em meses | ganlib2.prg |
| MCATGAR | CHAR | sim | Código de categoria de garantia — FK `ECATGAR`/`ASSURANT` | ganlib2.prg |
| MCATSEG | CHAR | sim | Código de categoria de seguro — FK `ECATGAR`/`ASSURANT` | ganlib2.prg |
| MDTUVEN | DATE | sim | Data da última venda do produto | ganlib2.prg |
| DTFLIN | DATE | sim | Data em que o produto ficou "fora de linha" | ganlib2.prg |
| ENVIAPARC | LOGICAL | sim | `.T.` = permite envio parcial de pedido para este produto | ganlib2.prg |
| MIMPSENCOM | CHAR(1) "S"/"N" | sim | `"S"` = produto "importado sob encomenda" | ganlib2.prg (RFS_13978) |
| HCATGAR | CHAR | sim | Categoria de garantia — dado espelhado da ficha de fábrica (`H`=EFHPROD) | ganlib2.prg |
| HCATSEG | CHAR | sim | Categoria de seguro — dado espelhado da ficha de fábrica | ganlib2.prg |
| HCUB2 | NUMBER | sim | Cubagem — variante espelhada da ficha de fábrica | ganlib2.prg |
| HDTAPROV | DATE | sim | Data de aprovação do produto (ficha de fábrica) | ganlib2.prg |
| HGARFABMES | NUMBER | sim | Garantia de fábrica, em meses | ganlib2.prg |
| HLINHA | CHAR | sim | Linha — espelho vindo da ficha de fábrica | ganlib2.prg |
| SR_RECNO | NUMBER | sim | Coluna técnica de controle de migração Oracle (recno espelhado) | consumos.prg, gan_23f.prg |

### Relacionamentos

- `MFAB+MCOD` (chave) → `EC_ERE.RECOD` / `ERECOMP.RECOD` — itens de nota fiscal de entrada (domínio
  fiscal, ver `02-fiscal-entrada-edi-compras.md`)
- `MLINHA` → `ELINHA.NCOD` — linha de produto
- `MPROD` → `EPRODUT.PCOD` — classificação/tipo de produto para canal digital/marketplace
- `MCAT` → `ECATEG.código` — categoria do produto `[INFERÊNCIA]`
- `MCATGAR` → `ECATGAR`/`ASSURANT` — categoria de garantia estendida
- `MCATSEG` → `ECATGAR`/`ASSURANT` — categoria de seguro
- `MCARACT` → `ECARACT.TCOD` — ficha de características técnicas (mesma origem de `TALT/TLARG/TPROF`)
- `MFAB+MCOD` → `EPREEAN.PCOD` — vínculo de EAN/código de barras (ver `EPREEAN`)
- `MFAB+MCOD` → `DETENT.EAN` / `DETENTLIB.EAN` (indireto via cadastro de barras) — conferência de
  recebimento por EAN
- `MFAB+MCOD` → `FICM_EXC.ECOD` — regra fiscal de exceção de ICMS por produto+UF
- Migração Oracle: alias `MAT` ↔ tabela física `ECADMAT`

### Rotinas .prg relevantes

- `cadprod_corp.prg` — exportação do cadastro de produtos (MAT) para sistemas corporativos (inclui
  custo de reposição, NCM, código de barras)
- `ganlib3.prg` (função `AdicionaServ`) — cria registros em `MAT` para serviços/garantias avulsas,
  define todos os campos obrigatórios mínimos e associa `MLINHA` via `ELINHA`
- `edi.prg` / `edi_man.prg` — integração EDI de produtos, posiciona `MAT` por ordem 3
- `gan_supply.prg` — telas de manutenção/consulta de produto (bloqueio, disponibilidade)
- `calcula_otb.prg` — cálculo de OTB (open-to-buy) por linha/fabricante, usa ordem 2 (`MLINHA+MFAB+MCOD`)
- `apura_cub_estoque.prg` — apuração de cubagem de estoque usando `MC3`/`HCUB2`
- `ganlib2.prg` — maior concentração de lógica de custo de reposição (`MREPS`, `MVPREP`, `MCR_BNF` etc.)
- `libintegra.prg` — integração com `EPRODUT` (categoria/tipo de produto para canal digital)

### Observações / Inferências assumidas

- Muitos campos de custo (`MREPS`, `MVPREP`, `MRT_ANT`, `MRT_ATU`, `MUPCOMP`, `MVPCOMP`, variantes
  `_BNF`/`_AVP`) representam diferentes "fotografias" temporais/contratuais do custo de reposição do
  produto; a semântica exata de cada variante não está documentada em nenhum comentário e foi inferida
  pelo padrão de uso (atribuições cruzadas entre elas em rotinas de fechamento de custo).
- Dois trechos de código (`extrai_cad.prg:220`, `ganlib4.prg:14017`) usam `MAT->PDESC` e
  `MAT->PLATIVOGY` — campos com prefixo `P`, incompatível com o padrão `M`/`H`/`T` do restante da
  tabela. É provável que, nesses pontos específicos, o alias `mat`/`tmpmat` esteja de fato apontando
  para uma tabela temporária derivada de `EPRODUT` (que usa prefixo `P`) e não para o `MAT` físico —
  **não foram incluídos na lista de campos por serem prováveis falsos positivos de alias reutilizado**.
- Tamanho de `MDESC` inferido em 53 posições a partir de um único `padr(...,53)`; pode divergir do
  tamanho real da coluna Oracle.

---

## EPRODUT

**Propósito de negócio:** Classificação complementar de produto para canais digitais/marketplace —
categoria, subcategoria e tipo do produto usados na publicação/integração e-commerce. Chaveada por
`PCOD`, que corresponde ao `MAT->MPROD` (código curto de tipo/família), não ao SKU completo
`MFAB+MCOD`. Nome físico provável: `EPRODUT` (citada em comentários de migração Oracle
`RFS36907 SP10`).

**Prefixo de campos:** `P`

**Chave de consulta / índice principal:**
- Ordem 1: `PCOD` — confirmado por comentário `gan_supply.prg`/`lib_drp.prg`
  (`EPRODUT->(DbSetOrder(1)) //01-pcod`) e por uso `EPRODUT->(DbSeek(MAT->mprod))`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PCOD | CHAR(2) | não | Código do tipo/produto — chave, igual a `MAT.MPROD` | bi_relatorio_coleta.prg |
| PDESC | CHAR | sim | Descrição do tipo de produto | extrai_cad.prg |
| PCATEG | CHAR | sim | Código de categoria (para integração e-commerce/marketplace) | lib_serv.prg |
| PCODCATEG | CHAR | sim | Código de categoria alternativo/externo (atribuído a partir de mapeamento de categoria do marketplace) | libintegra.prg |
| PGY | CHAR/LOGICAL | sim | Indicador relacionado a garantia estendida (GY) no contexto de tipo de produto | [INFERÊNCIA] |
| PLIN | CHAR | sim | Código de linha associado ao tipo de produto | [INFERÊNCIA] |
| PM1 | LOGICAL | sim | `.T.` = tipo de produto elegível a canal "M1" (marketplace/loja 1) | gan_1.prg, ganlib6.prg |
| PTIPPROD | CHAR/LOGICAL | sim | Tipo do produto (valor lógico observado em `libintegra.prg`, apesar do nome sugerir código) | libintegra.prg |
| PUSER | CHAR(10) | sim | Usuário responsável pela última alteração | [INFERÊNCIA] |
| SR_RECNO | NUMBER | sim | Coluna técnica de migração Oracle | [INFERÊNCIA] |

### Relacionamentos

- `PCOD` → `MAT.MPROD` — classificação de tipo/produto (relação muitos-para-um: vários SKUs de `MAT`
  compartilham o mesmo `MPROD`/`PCOD`)

### Rotinas .prg relevantes

- `bi_relatorio_coleta.prg` / `bi_relatorio_estoque.prg` — relatórios de BI que enriquecem `MAT` com
  o "Tipo" vindo de `EPRODUT`
- `cadprod_corp.prg` — exportação corporativa do cadastro (menciona `ECADMAT`/`EPRODUT` na mesma rotina)
- `libintegra.prg` — integração de categoria com marketplace, grava `PCODCATEG`/`PM1`/`PTIPPROD`
- `gan_supply.prg` / `lib_drp.prg` — abertura padrão da tabela em ordem 1
- `ean_coleta.prg` — coleta de EAN, referencia tipo de produto

### Observações / Inferências assumidas

- `PGY`, `PLIN`, `PUSER` não foram encontrados em atribuições diretas no grep amostral; presença
  inferida apenas pelo nome do campo — marcados `[INFERÊNCIA]` integral.

---

## PRODSERV

**Propósito de negócio:** Tabela de associação Produto × Serviço — define quais serviços (garantia
estendida, instalação, etc.) estão disponíveis/vinculados a um determinado produto, com vigência.

**Prefixo de campos:** nenhum prefixo curto — nomes por extenso (`CODPRODUTO`, `CODSERVICO`, ...).

**Chave de consulta / índice principal:**
- Ordem 1: `CODPRODUTO` (isolado) — usado para localizar todos os serviços de um produto.
- Ordem 2: `CODPRODUTO + CODSERVICO` — confirmado por comentário em várias rotinas
  (`prodserv->(dbsetorder(2)) // codproduto + codservico`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CODPRODUTO | CHAR(14) | não | Código do produto — provável `MFAB+MCOD` (SKU) | ganlib1.prg, ganlib2.prg |
| CODSERVICO | CHAR | não | Código do serviço associado (garantia/instalação) | gan_1.prg |
| DT_INICIO | DATE | sim | Data de início de vigência da associação | [INFERÊNCIA] |
| DT_FIM | DATE | sim | Data de fim de vigência da associação | [INFERÊNCIA] |
| LAST_UPD | DATE/DATETIME | sim | Data/hora da última atualização do registro | [INFERÊNCIA] |

### Relacionamentos

- `CODPRODUTO` → `MAT.MFAB+MCOD` (SKU) `[INFERÊNCIA]`
- `CODSERVICO` → tabela de serviços/garantias (fora do escopo deste domínio — ver `gan_1.prg` linha
  ~87256, filtro por `codservico`)

### Rotinas .prg relevantes

- `gan_1.prg` — tela de browse/filtro de produto×serviço (linhas ~87250-87520)
- `ganlib1.prg`, `ganlib2.prg`, `ganlib4.prg` — consultas para disponibilizar serviços de um produto
  em telas de venda
- `gan_2.prg` — manutenção da associação

### Observações / Inferências assumidas

- `DT_INICIO`/`DT_FIM`/`LAST_UPD` não localizados em atribuições diretas no grep amostral; presença
  inferida apenas pelos nomes de campo.

---

## ELINHA

**Propósito de negócio:** Cadastro de linhas de produto (agrupamento de categoria comercial, por
fabricante) — usado para segmentar produtos em relatórios de compras/estoque, cálculo de OTB e regras
de margem/lucro por linha.

**Prefixo de campos:** `N`

**Chave de consulta / índice principal:**
- Ordem 1: `NCOD` (código da linha) — confirmado por `elinha->(DbSetOrder(1), DbSeek(MAT->mlinha))`
  e por comentário explícito em `ganlib6.prg` (`elinha->(DbSetOrder(1))    // IN7210695`).
- Ordem 2: uso pontual em `ganlib6.prg` (`elinha->(DbSetOrder(2))`) sem comentário de composição —
  provável ordenação alternativa por `NLINHA` (descrição) `[INFERÊNCIA]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NCOD | CHAR(2) | não | Código da linha — chave, igual a `MAT.MLINHA` | bi_relatorio_coleta.prg, gan_abce.prg |
| NLINHA | CHAR | sim | Nome/descrição da linha | ganlib6.prg |
| NFAB | CHAR(2) | sim | Código do fabricante associado à linha | [INFERÊNCIA] |
| NLUCRO | NUMBER | sim | Percentual de lucro/margem padrão da linha | [INFERÊNCIA] |
| NCLUCRO | NUMBER | sim | Percentual de lucro/margem — variante ("C"lucro) | [INFERÊNCIA] |
| NSIGLA | CHAR | sim | Sigla curta da linha | [INFERÊNCIA] |
| NUSER | CHAR(10) | sim | Usuário responsável pela última alteração | [INFERÊNCIA] |

### Relacionamentos

- `NCOD` → `MAT.MLINHA` — um-para-muitos (uma linha agrupa vários SKUs)

### Rotinas .prg relevantes

- `bi_relatorio_coleta.prg` / `bi_relatorio_estoque.prg` — relatórios de BI que enriquecem `MAT` com
  a descrição da linha
- `calcula_otb.prg` — cálculo de OTB usando ordem 2 de `MAT` (`MLINHA+MFAB+MCOD`) e `ELINHA` para
  agregação
- `ganlib6.prg` (função `AdicionaServ`) — cria produtos de serviço avulsos e resolve `MLINHA` via
  `ELINHA->(dbseek(...))`
- `bloqprod.prg` — bloqueio de produtos por linha
- `estoqmin.prg` — parametrização de estoque mínimo por linha
- `cadprod_corp.prg` — exportação corporativa

### Observações / Inferências assumidas

- `NFAB`, `NLUCRO`, `NCLUCRO`, `NSIGLA`, `NUSER` presentes apenas como nomes de campo no grep de
  aliases (`ELINHA->NFAB` etc.); não foi localizada atribuição/leitura direta com contexto de negócio
  claro na amostra lida — mantidos como `[INFERÊNCIA]` quanto ao propósito exato.

---

## EREDV

**Propósito de negócio:** Tabela de vínculo entre um documento de **entrada** de devolução (`ERENT`,
domínio fiscal) e o documento de **venda** original que está sendo devolvido (`FRSAID`). Usada para
"identificar documento origem da devolução de compra/venda" (comentário original:
`Jose Fischer - Demanda FSOUT00001052 - identificar doc origem devolução de compra`). Cada linha
identifica, para uma nota de entrada de devolução, a nota de saída original (documento externo/interno,
fornecedor/cliente, quantidade).

**Prefixo de campos:** `DV` (predominante); campos de cabeçalho sem prefixo (`EMP`, `FIL`, `SERIE`,
`TIPDOC`, `CODFOR`).

**Chave de consulta / índice principal:**
- Ordem 3: `DVEMP + DVFIL + DVNUM + DVSERIE` — confirmado por comentário `WDB CR3666` em `gan_1.prg`
  (`eredv->(DBSETORDER(3), DBSEEK(STR(nFir,1)+ffir+STR(nx,6)+cSerieAux))`, seguido de validação
  `eredv->dvemp==nFir .and. eredv->dvfil==fFir .and. eredv->dvnum==nx`).
- Ordem 2: `EMP + FIL + <número NF 6 ou 9 dígitos> + SERIE + CODFOR` — usado em `relst.prg`
  (`dbseek(STR(empresa,1)+filial+STR(nf,9)+serie+codfor)`) `[INFERÊNCIA quanto à ordem exata]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMP | NUMBER(1) | não | Código da empresa (cabeçalho) | relst.prg |
| FIL | CHAR(2) | não | Código da filial (cabeçalho) | relst.prg |
| SERIE | CHAR(2) | sim | Série do documento de entrada | gan_2.prg |
| TIPDOC | CHAR(2) | sim | Tipo de documento (espelho de `ERENT.TTIPDOC`) | gan_2.prg |
| CODFOR | CHAR(6-7) | sim | Código do fornecedor/cliente (espelho de `ERENT.TFOR`) | gan_2.prg |
| DOCINT | NUMBER(9) | sim | Número do documento interno (espelho de `ERENT.TDOCINT`) | gan_2.prg |
| DTINT | DATE | sim | Data interna do documento (espelho de `ERENT.TDTINT`) | gan_2.prg |
| DOCEXT | NUMBER(9) | sim | Número do documento externo (nota do fornecedor/devolução) | gan_2.prg |
| DTEXT | DATE | sim | Data de emissão do documento externo | [INFERÊNCIA] |
| DVEMP | NUMBER(1) | não | Empresa — 1ª parte da chave (ordem 3) | gan_1.prg |
| DVFIL | CHAR(2) | não | Filial — 2ª parte da chave (ordem 3) | gan_1.prg |
| DVNUM | NUMBER(6) | não | Número da nota de venda original devolvida — 3ª parte da chave | gan_1.prg |
| DVSERIE | CHAR(2) | não | Série da nota de venda original — 4ª parte da chave | gan_1.prg |
| DVCOD | CHAR(14) | sim | Código do produto (provável SKU, `MFAB+MCOD`) | [INFERÊNCIA] |
| DVQTE | NUMBER | sim | Quantidade devolvida | [INFERÊNCIA] |
| DVUNIT | NUMBER | sim | Valor unitário | [INFERÊNCIA] |
| DVDT | DATE | sim | Data associada ao registro (venda original?) | [INFERÊNCIA] |

### Relacionamentos

- `DVEMP+DVFIL+DVNUM+DVSERIE` → `FRSAID` (`SEMP+SFIL+SNUMDOC+SSERIE`) — nota de venda original que
  está sendo devolvida (domínio fiscal de saída)
- `EMP+FIL+DOCINT` → `ERENT.TEMP+TFIL+TDOCINT` — nota de entrada de devolução (documento "remito")
- `DVCOD` → `MAT.MFAB+MCOD` `[INFERÊNCIA]`

### Rotinas .prg relevantes

- `gan_1.prg` — grava `EREDV` a partir de `ERENT` no momento do lançamento da devolução
  (`eredv->(dbappend())` copiando `EMP/FIL/DOCINT/...` de `erent`)
- `relst.prg` — relatórios de conciliação usando ordem 2
- `cor_preromwms.prg` — cruzamento com romaneio WMS de devolução
- `emiss_nfcompl.prg` — emissão de NF complementar referenciando devolução
- `lib_wms.prg` — integração WMS de entrada por devolução

### Observações / Inferências assumidas

- Layout de campos parcialmente reconstruído — a maioria dos campos de cabeçalho (`DOCINT`, `DTINT`,
  `DOCEXT`, etc.) foi vista apenas em uma única atribuição (`gan_1.prg`, bloco de `dbappend`), sem
  leituras adicionais que confirmassem tipo/tamanho.

---

## EREDZECF

**Propósito de negócio:** Registro histórico das reduções Z (fechamento diário) dos ECF (Emissores de
Cupom Fiscal / caixas registradoras de loja). Cada linha representa uma redução Z de um caixa, contendo
contadores fiscais (CRO, CRZ, COO), venda líquida do dia e grande total inicial/final — usado para
conciliação de caixa e auditoria fiscal.

**Prefixo de campos:** `E`

**Chave de consulta / índice principal:**
- Ordem 1: `EEMP + EFIL + DTOS(EDATA)` — confirmado (`eredzecf->(DbSetOrder(1), DbSeek(Str(nCodEmp,1)+cFilial+DtoS(dData)))`).
- Ordem 3: `EEMP + EFIL + ENUMSERIE + DTOS(EDATA)` — confirmado (`Eredzecf->(DbSetOrder(3), DbSeek(Str(nCodEmp,1)+cFilial+Ecadecf->ENUMSERIE+DtoS(dData)))`).
- Ordem 4: `EEMP + ENUMSERIE + DTOS(EDATA) + ENUM_CRZ` — confirmado por comentário explícito
  (`eredzecf->(DbSetOrder(4)) // str(eemp, 1) + enumserie + dtos(edata) + enum_crz`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EEMP | NUMBER(1) | não | Código da empresa | nfp_ecf.prg |
| EFIL | CHAR(2) | não | Código da filial | nfp_ecf.prg |
| EDATA | DATE | não | Data do movimento/redução Z | nfp_ecf.prg |
| EDATA_REF | DATE | sim | Data de referência (contábil, pode diferir de `EDATA`) | [INFERÊNCIA] |
| ENUM_CAIXA | CHAR/NUMBER | sim | Número do caixa/PDV | [INFERÊNCIA] |
| ENUMSERIE | CHAR | não | Número de série do equipamento ECF | nfp_ecf.prg |
| ENUM_COO | NUMBER | sim | Contador de Ordem de Operação (COO) final do dia | nfp_ecf.prg |
| ENUM_COO_I | NUMBER | sim | Contador COO inicial do dia | [INFERÊNCIA] |
| ENUM_COO_F | NUMBER | sim | Contador COO final do dia (redundante/alternativo a `ENUM_COO`) | [INFERÊNCIA] |
| ENUM_CRO | NUMBER | sim | Contador de Reinício de Operação (CRO) | nfp_ecf.prg |
| ENUM_CRZ | NUMBER | não | Contador de Redução Z (CRZ) — parte da chave (ordem 4) | nfp_ecf.prg |
| EGT_I | NUMBER | sim | Grande Total inicial do dia | [INFERÊNCIA] |
| EGT_F | NUMBER | sim | Grande Total final do dia | [INFERÊNCIA] |
| EVDA_LIQ | NUMBER | sim | Valor de venda líquida do dia (apurado na redução Z) | nfp_ecf.prg |
| EVL_ACUM | NUMBER | sim | Valor acumulado (venda acumulada) | nfp_ecf.prg |
| EHORA_REF | CHAR(8) | sim | Hora de referência do fechamento | [INFERÊNCIA] |
| EIP | CHAR/NUMBER | sim | Indicador de posição/processo (não confirmado) | [INFERÊNCIA] |
| EUSER | CHAR(10) | sim | Usuário responsável pelo lançamento/conferência | [INFERÊNCIA] |

### Relacionamentos

- `EEMP+EFIL` → empresa/filial (cabeçalho corporativo)
- Vínculo lógico (não por FK direta) com o fechamento de caixa diário (`CAIXA_ECF`/`ECADECF`) — o
  parâmetro `Ecadecf->ENUMSERIE` é usado diretamente na chave de busca

### Rotinas .prg relevantes

- `nfp_ecf.prg` — leitura/consolidação de reduções Z para geração de NFP (Nota Fiscal Paulista?) /
  conciliação fiscal
- `caixa_ecf.prg` — operação de caixa ECF
- `monitornfp.prg` — monitoramento de emissão fiscal
- `safx_manual.prg` / `safx_manua_15062026l.prg` — apuração manual de SAF-X/redução Z
- `gan_467.prg`, `ganlib4.prg` — relatórios/consolidação de vendas por caixa

### Observações / Inferências assumidas

- Vários campos (`EDATA_REF`, `ENUM_CAIXA`, `ENUM_COO_I/F`, `EGT_I/F`, `EHORA_REF`, `EIP`, `EUSER`)
  aparecem apenas nos resultados de grep de aliases, sem contexto de atribuição lido nesta análise —
  descrição baseada em convenção de nomenclatura fiscal ECF (padrão SAT/ECF brasileiro), não em
  evidência direta de uso.

---

## ECIDENT

**Propósito de negócio:** Parametrização de prazo e horário de corte de entrega por **cidade destino**,
por filial de origem (CD) e transportadora. Usada para calcular data prevista de entrega e para
bloquear pedidos após o horário de corte. Nome provável: "Entrega Cidade Destino".

**Prefixo de campos:** `C`

**Chave de consulta / índice principal:**
- Ordem 1 (default): `CEMP + CFILORIG` — confirmado por uso em `altera_hcorte_transp.prg`
  (`ecident->(dbseek(str(nCOD_EMPRESA,1)+ccodCD))`, seguido de filtro `cemp==... .and. cfilorig==...`).
- Ordem 2: `CCIDDEST` — confirmado por comentário explícito em `ganlib3.prg`
  (`ecident->( DBSETORDER(2)) // cciddest`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CEMP | NUMBER(1) | não | Código da empresa | altera_hcorte_transp.prg |
| CFILORIG | CHAR(2) | não | Filial de origem (CD expedidor) — parte da chave 1 | altera_hcorte_transp.prg |
| CCIDDEST | CHAR | sim | Código/sigla da cidade de destino — chave alternativa (ordem 2) | ganlib3.prg |
| CSIGLACID | CHAR | sim | Sigla da cidade destino | [INFERÊNCIA] |
| CTRANSP | CHAR(6-7) | sim | Código da transportadora responsável pela rota | altera_hcorte_transp.prg |
| CHORACORTE | CHAR(5-8) | sim | Horário de corte para pedidos daquela cidade/transportadora | altera_hcorte_transp.prg |
| CDIASANT | NUMBER | sim | Dias de antecedência necessários para entrega | [INFERÊNCIA] |
| CDIASOK | NUMBER | sim | Dias considerados "ok"/dentro do prazo padrão | [INFERÊNCIA] |

### Relacionamentos

- `CFILORIG` → filial/CD expedidor
- `CTRANSP` → `SCADGER.RCOD` (cadastro de transportadora) `[INFERÊNCIA]`
- Vínculo lógico com `ECIDENT` sendo consultada por rotinas de cálculo de prazo de entrega junto de
  `TERRAINHD.DTPREVCOL`/`DTPREVTRAN` (mesmo processo de negócio, tabelas distintas)

### Rotinas .prg relevantes

- `altera_hcorte_transp.prg` — manutenção em lote do horário de corte por cidade/transportadora
- `caixa.prg` / `caixa_lib.prg` — consulta no fluxo de venda para validar prazo de entrega
- `exporta_venda_futura.prg` — exportação de vendas futuras considerando prazo de cidade destino
- `emite_rem_ant.prg` — emissão de remessa antecipada
- `duplica_dados.prg` — duplicação de parametrização entre filiais/cidades
- `ganlib2.prg`, `gan_1.prg` — cálculo de data prevista de entrega no fluxo de pedido

### Observações / Inferências assumidas

- `CDIASANT`/`CDIASOK` inferidos apenas pelo nome do campo — não foi lida atribuição/leitura direta
  na amostra de código revisada.

---

## FCADTAB

**Propósito de negócio:** Cadastro de **tabelas de preço/venda** (não confundir com tabela de banco de
dados) — cada registro é uma "tabela comercial" identificada por número (`TNUM`), com vigência,
parametrização de canal (loja física × e-commerce), regras de encargos/juros, cliente de faturamento
padrão e escopo geográfico (UF/regional/fuso). É referenciada extensivamente por rotinas de pedido,
faturamento e API de preço.

**Prefixo de campos:** `T`

**Chave de consulta / índice principal:**
- Ordem 1: `TNUM + TFILIAL` — inferido pelo padrão universal de `DbSeek(<var>+"00")` onde `<var>` é
  sempre um valor de tabela (`btab`, `stab`, `tnum`) concatenado com filial `"00"` (matriz/padrão);
  reforçado por `seek fcadtab->tnum+fcadtab->tfilial+ftabfix->fcod` em `gan_23f.prg` `[INFERÊNCIA
  quanto à exatidão da composição, mas alta confiança quanto aos dois campos]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TNUM | CHAR(2) | não | Número/código da tabela de preço — 1ª parte da chave | gan_23f.prg |
| TFILIAL | CHAR(2) | não | Filial de aplicação da tabela ("00" = padrão/matriz) — 2ª parte da chave | ganlib2.prg |
| TDESC | CHAR | sim | Descrição da tabela | [INFERÊNCIA] |
| TDESCMX | CHAR | sim | Descrição estendida/máxima (nome longo) | [INFERÊNCIA] |
| TNEG | CHAR(2) | sim | Tipo de negócio ("LJ" = Loja, entre outros) — usado em regras de filtro (`fcadtab->tneg=="LJ"`) | lib_bi.prg, ganlib2.prg |
| TUF | CHAR(2) | sim | UF de referência da tabela | [INFERÊNCIA] |
| TREGIONAL | CHAR | sim | Código regional da tabela | [INFERÊNCIA] |
| TREFUSO | NUMBER | sim | Fuso horário associado (para tabelas com corte por horário local) | [INFERÊNCIA] |
| TFATCLI | CHAR | sim | Cliente de faturamento padrão associado à tabela | ganlib2.prg (`fcadtab->tfatcli`) |
| TBINI | DATE | sim | Data de início de vigência da tabela | [INFERÊNCIA] |
| TBFIM | DATE | sim | Data de fim de vigência da tabela | [INFERÊNCIA] |
| TBEINI | DATE | sim | Data de início de vigência — variante "E" (específica) | [INFERÊNCIA] |
| TBEFIM | DATE | sim | Data de fim de vigência — variante "E" | [INFERÊNCIA] |
| TTABATIVA | LOGICAL | sim | `.T.` = tabela ativa | [INFERÊNCIA] |
| TTABM1 | CHAR/LOGICAL | sim | Indicador/vínculo com tabela "M1" (marketplace/canal 1) | [INFERÊNCIA] |
| TEHCANAL | LOGICAL | sim | `.T.` = tabela é de canal e-commerce/digital | [INFERÊNCIA] |
| TDIASFREE | NUMBER | sim | Dias de frete grátis associados à tabela | [INFERÊNCIA] |
| TENCARGOS | NUMBER | sim | Percentual de encargos financeiros da tabela | [INFERÊNCIA] |
| TTXJUR | NUMBER | sim | Taxa de juros da tabela | [INFERÊNCIA] |
| TSEQN | NUMBER | sim | Sequencial interno | [INFERÊNCIA] |
| TCESP1 | CHAR/NUMBER | sim | Campo de configuração especial 1 | [INFERÊNCIA] |
| TCESP2 | CHAR/NUMBER | sim | Campo de configuração especial 2 | [INFERÊNCIA] |
| TXESP1 | NUMBER | sim | Taxa especial 1 | [INFERÊNCIA] |
| TXESP2 | NUMBER | sim | Taxa especial 2 | [INFERÊNCIA] |
| REVETB | CHAR/LOGICAL | sim | Indicador de revisão/revenda da tabela (prefixo diferente, provável campo legado) | [INFERÊNCIA] |
| REVETBE | CHAR/LOGICAL | sim | Variante de `REVETB` | [INFERÊNCIA] |
| TAF | CHAR/NUMBER | sim | Campo não identificado (nome muito curto) | [INFERÊNCIA] |

### Relacionamentos

- `TNUM` → `MAT.MTAB`/estrutura de precificação (`FTABPR`, fora deste domínio) — tabela de preço usada
  para localizar o preço de venda de cada SKU
- `TFATCLI` → `SCADGER.RCOD` (cliente de faturamento) `[INFERÊNCIA]`
- `TNUM+TFILIAL` → `FCADCEL` (indireto — tabelas de celular também referenciam número de tabela em
  alguns fluxos de importação, ver `bi_importa_operadora.prg`)

### Rotinas .prg relevantes

- `api-pricing.prg` — API de consulta de preço, usa `FCADTAB` para validar tabela vigente
- `api-order-srv.prg`, `api-billing-invoice.prg` — serviços de pedido/faturamento que resolvem tabela
- `ganlib2.prg` — regra de cliente de faturamento padrão por tabela (`entrega_cd`)
- `lib_bi.prg` — regra de canal (loja × outros) usando `TNEG`
- `bi_importa_operadora.prg`, `bi_importa_servicos.prg` — importação de tabelas de operadora/serviço
- `bloqprod.prg` — bloqueio de produto por tabela

### Observações / Inferências assumidas

- A composição exata da chave primária (`TNUM+TFILIAL`) é inferida por padrão de uso consistente
  (`valor + "00"`), não por comentário explícito de `DbSetOrder`. A maioria dos ~27 campos não teve
  atribuição/leitura direta localizada na amostra de código lida e foi documentada apenas pelo nome —
  recomenda-se validação adicional antes de reescrita de sistema.

---

## FCADCEL

**Propósito de negócio:** Catálogo de **planos de celular** vendidos em loja (produto de serviço de
telecomunicações) — operadora, tipo/modalidade de plano, preço e sequência de exibição. Alimentado por
importação de arquivo (`Imp_Celular`).

**Prefixo de campos:** `E`

**Chave de consulta / índice principal:**
- Ordem 1: `EOPER + ETIP` (operadora + tipo de plano) — inferido por
  `FCADCEL->(DbSeek(cOPERADORA+cCOD_PLANO))` / `fcadcel->(DbSeek(vOper+vTip))`.
- Ordem 2: uso pontual sem contexto de composição observado (`FCADCEL->(DbSetOrder(2))`)
  `[INFERÊNCIA]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ECOD | CHAR | sim | Código do plano/registro | [INFERÊNCIA] |
| EOPER | CHAR | não | Código da operadora de telefonia — parte da chave | imp_celular.prg, caixa_lib.prg |
| ETIP | CHAR | não | Código/tipo do plano — parte da chave | caixa_lib.prg |
| EMODAL | CHAR | sim | Modalidade do plano (pré-pago, pós-pago, controle, etc.) | [INFERÊNCIA] |
| ETECEL | CHAR | sim | Tecnologia da linha/aparelho associado | [INFERÊNCIA] |
| EPREPOS | CHAR/LOGICAL | sim | Indicador "pré/pós"-pago | [INFERÊNCIA] |
| EATIVO | LOGICAL | sim | `.T.` = plano ativo | [INFERÊNCIA] |
| EATVO | LOGICAL | sim | Variante de `EATIVO` (possível duplicidade/erro de digitação histórico) | [INFERÊNCIA] |
| ESEQ | NUMBER | sim | Sequência de exibição do plano | [INFERÊNCIA] |
| EVPC | NUMBER | sim | Valor do plano (venda ao cliente) | [INFERÊNCIA] |
| EVR_PLANO | NUMBER | sim | Valor de referência do plano | [INFERÊNCIA] |

### Relacionamentos

- `EOPER` → cadastro de operadoras (fora do escopo lido; possivelmente `SCADGER` ou tabela dedicada)
- Vínculo lógico com `MAT`/`PRODSERV` — o plano de celular pode ser vendido como "serviço" atrelado a
  um produto físico (aparelho) `[INFERÊNCIA, sem FK direta localizada]`

### Rotinas .prg relevantes

- `imp_celular.prg` — importação de arquivos de planos de celular (rotina de origem/manutenção)
- `caixa_lib.prg` — consulta de plano no fluxo de venda/liberação de caixa
- `gan_23f.prg` — regras de venda vinculadas a plano de celular
- `ganlib2.prg` — apoio a regras de venda com celular

### Observações / Inferências assumidas

- A maior parte dos campos não teve atribuição localizada no grep amostral (apenas presença como
  `FCADCEL->CAMPO` em condições/leituras); estrutura reconstruída majoritariamente por convenção de
  nome. `EATIVO`/`EATVO` coexistindo sugere possível campo legado duplicado/renomeado ao longo do
  tempo — não confirmado.

---

## TERRALIB

**Propósito de negócio:** Tabela de **itens/linhas de pedido** originados de canais digitais
(hotsite/marketplace — herança do nome "Terra", antigo portal de e-commerce parceiro). Contém dados de
liberação/status do pedido, forma de captura, vendedor, prazo de boleto e vínculo com o pedido físico
GAN. É o par "detalhe" de `TERRAINHD` (cabeçalho).

**Prefixo de campos:** `T`

**Chave de consulta / índice principal:**
- Ordem 1: `TPED` (número do pedido do site) — confirmado por uso massivo
  `terralib->(dbsetorder(1),dbseek(cPedSite))`.
- Ordem 2: `TCODLST` ou código com prefixo "CH"/"C" + pedido — usado em conciliação de boletos
  (`terralib->(DbSetOrder(2), DbSeek("CH"+AllTrim(retbolbrad->pedterra)))`) `[INFERÊNCIA quanto ao
  campo exato — possivelmente TCODLST ou TID_HOTSIT]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TPED | CHAR | não | Número do pedido do site/hotsite — chave (ordem 1) | findordertrack.prg |
| TPEDTER | CHAR | sim | Número de pedido "Terra" (nome legado alternativo a `TPED`) | [INFERÊNCIA] |
| TEMP | NUMBER(1) | sim | Código da empresa | [INFERÊNCIA] |
| TFIL | CHAR(2) | sim | Código da filial | [INFERÊNCIA] |
| TCLI | CHAR | sim | Código do cliente | [INFERÊNCIA] |
| TCOD | CHAR(14) | sim | Código do produto (SKU) do item | [INFERÊNCIA] |
| TQTE | NUMBER | sim | Quantidade do item | [INFERÊNCIA] |
| TDATA | DATE | sim | Data do pedido/item | [INFERÊNCIA] |
| TDTENTREGA | DATE | sim | Data prevista/realizada de entrega | [INFERÊNCIA] |
| TDTLIB | DATE | sim | Data de liberação do item/pedido | [INFERÊNCIA] |
| TSTATUS | CHAR | sim | Status do item/pedido no fluxo digital | [INFERÊNCIA] |
| TSTATUSERV | CHAR | sim | Status do serviço associado (garantia/instalação) | [INFERÊNCIA] |
| TCODTABOR | CHAR(2) | sim | Código da modalidade/tabela de origem — valores observados "CC" e "TL" (Click&Collect / retira loja, telemarketing) | findordertrack.prg |
| TCODSITE | CHAR | sim | Código do site/canal de origem | [INFERÊNCIA] |
| TCODCF | CHAR | sim | Código do centro de fulfillment/CD | [INFERÊNCIA] |
| TCODLST | CHAR | sim | Código de lista/lote de pedidos (possível chave da ordem 2) | [INFERÊNCIA] |
| TVENDEDOR | CHAR | sim | Código do vendedor associado | [INFERÊNCIA] |
| TGERENTE | CHAR | sim | Código do gerente responsável | [INFERÊNCIA] |
| TPRAZO_BOL | NUMBER | sim | Prazo (dias) para pagamento do boleto | [INFERÊNCIA] |
| TPORC_COMI | NUMBER | sim | Percentual de comissão | [INFERÊNCIA] |
| TFRETE | NUMBER | sim | Valor do frete do item | [INFERÊNCIA] |
| TEMBRULHO | CHAR/LOGICAL | sim | Indicador/tipo de embrulho para presente | [INFERÊNCIA] |
| TOBS | CHAR/MEMO | sim | Observações do item/pedido | [INFERÊNCIA] |
| TUNIT | NUMBER | sim | Valor unitário do item | [INFERÊNCIA] |
| TCPG | CHAR | sim | Condição de pagamento | [INFERÊNCIA] |
| TSISORIG | CHAR | sim | Sistema de origem do pedido (ex.: VTEX, hotsite legado) | [INFERÊNCIA] |
| THORA | CHAR(8) | sim | Hora do pedido/item | [INFERÊNCIA] |
| TSUBTAB | CHAR | sim | Subtabela de preço aplicada | [INFERÊNCIA] |
| TTAB | CHAR | sim | Tabela de preço aplicada — FK `FCADTAB.TNUM` | [INFERÊNCIA] |
| TTPLIB | CHAR | sim | Tipo de liberação | [INFERÊNCIA] |
| TUSER | CHAR(10) | sim | Usuário responsável | [INFERÊNCIA] |
| TRESPRECEB | CHAR | sim | Responsável pelo recebimento | [INFERÊNCIA] |
| TSMILE | CHAR/NUMBER | sim | Campo relacionado a programa de pontos "Smiles" (parceria aérea)? | [INFERÊNCIA] |
| TID_HOTSIT | CHAR | sim | Identificador do pedido no hotsite | [INFERÊNCIA] |
| TNOME_HOTS | CHAR | sim | Nome do cliente no hotsite | [INFERÊNCIA] |
| TCAPTURACD | CHAR/LOGICAL | sim | Indicador de captura pelo CD | [INFERÊNCIA] |
| TAXBENEF | NUMBER | sim | Taxa de benefício associada | [INFERÊNCIA] |
| TNF | CHAR/NUMBER | sim | Número da NF vinculada ao item | [INFERÊNCIA] |
| TPLN_PRIME | CHAR/LOGICAL | sim | Indicador de plano "Prime" | [INFERÊNCIA] |
| TPEDSERVAV | CHAR | sim | Pedido de serviço avulso vinculado | [INFERÊNCIA] |
| PRIORIZADO | CHAR/LOGICAL | sim | Indicador de pedido priorizado | [INFERÊNCIA] |
| SR_RECNO | NUMBER | sim | Coluna técnica de migração Oracle | [INFERÊNCIA] |

### Relacionamentos

- `TPED` → `TERRAINHD.PEDIDO` — cabeçalho do pedido digital correspondente
- `TCOD` → `MAT.MFAB+MCOD` `[INFERÊNCIA]`
- `TTAB` → `FCADTAB.TNUM` `[INFERÊNCIA]`

### Rotinas .prg relevantes

- `findordertrack.prg` — rastreamento de pedido por número (`TPED`), determina modalidade
  Click&Collect/telemarketing
- `caixa_lib.prg` — liberação de pedido de incentivo/site no caixa
- `cor_arr_wcs.prg` / `cor_dne_wcs.prg` — correção/integração com WCS (plataforma de e-commerce)
- `extrai_pedidos_logistica.prg` / `extrai_pedidos_logistica_hora.prg` — extração para logística
- `lib_vtex.prg` / `reenvia_status_vtex.prg` — integração com plataforma VTEX
- `ganlib2.prg` — conciliação de boletos via `TERRALIB`

### Observações / Inferências assumidas

- A esmagadora maioria dos campos foi documentada apenas pelo nome (grep de aliases), sem leitura de
  atribuição/uso — houve poucos comentários explícitos de composição de chave nesta tabela. Recomenda-se
  leitura aprofundada de `cor_terrainhd.prg`/`ganlib2.prg` (função em torno da linha 50360) e de rotinas
  de integração VTEX/WCS antes de qualquer reescrita.

---

## TERRAINHD

**Propósito de negócio:** Cabeçalho do **pedido digital** (hotsite/marketplace/VTEX) — dados do
cliente (CPF, RG, endereço, telefone), forma de pagamento, frete, datas previstas de coleta/transporte/
entrega e diversos indicadores de canal (VTEX, tradeup, voucher, Smiles). É a maior tabela em número de
campos únicos observados neste domínio (141). Possui rotina de correção de dados dedicada
(`cor_terrainhd.prg`) que valida/corrige CPF, RG e telefone contra o cadastro geral de clientes
(`SCADGER`).

**Prefixo de campos:** nenhum prefixo curto consistente — nomes por extenso (característica de tabela
alimentada por integração/import, não pelo padrão clássico xHarbour de 1 letra).

**Chave de consulta / índice principal:**
- Ordem 1: composta por tabela/canal + pedido — inferida por
  `terrainhd->(dbSeek(cTabela + AllTrim(tefsite->PEDSITE)))`, ou seja `TABELA + PEDIDO`
  `[INFERÊNCIA quanto à exatidão da composição]`.
- Campo `PEDIDO` é a referência de negócio universal usada em telas/logs (`"Processando : " +
  terrainhd->PEDIDO`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PEDIDO | CHAR | não | Número do pedido digital — chave de negócio | cor_terrainhd.prg |
| TABELA | CHAR | sim | Código da tabela/canal de venda associado ao pedido | terrainhd->(dbSeek(cTabela+...)) |
| CPF | CHAR(11 ou 14 c/ máscara) | sim | CPF do cliente | cor_terrainhd.prg |
| RG | CHAR | sim | RG do cliente (corrigido/validado por rotina) | cor_terrainhd.prg |
| NOME | CHAR | sim | Nome do cliente | [INFERÊNCIA] |
| NOMESOCIAL | CHAR | sim | Nome social do cliente | [INFERÊNCIA] |
| SEXO | CHAR(1) | sim | Sexo do cliente | [INFERÊNCIA] |
| DATANASC | DATE | sim | Data de nascimento do cliente | [INFERÊNCIA] |
| TELEFONE | CHAR | sim | Telefone residencial/principal (validado/corrigido) | cor_terrainhd.prg |
| CELULAR | CHAR | sim | Telefone celular | [INFERÊNCIA] |
| EMAIL | CHAR | sim | E-mail do cliente | [INFERÊNCIA] |
| ENDERECO | CHAR | sim | Logradouro de entrega | [INFERÊNCIA] |
| LOGR | CHAR | sim | Logradouro (variante/abreviado) | [INFERÊNCIA] |
| TIPOLOGR | CHAR | sim | Tipo de logradouro (Rua, Av., etc.) | [INFERÊNCIA] |
| COMPLEM | CHAR | sim | Complemento do endereço | [INFERÊNCIA] |
| BAIRRO | CHAR | sim | Bairro | [INFERÊNCIA] |
| CIDADE | CHAR | sim | Cidade de entrega | [INFERÊNCIA] |
| ESTADO | CHAR(2) | sim | UF de entrega | [INFERÊNCIA] |
| CEP | CHAR(8-9) | sim | CEP de entrega | [INFERÊNCIA] |
| LATITUDE | NUMBER | sim | Latitude do endereço de entrega | [INFERÊNCIA] |
| LONGITUDE | NUMBER | sim | Longitude do endereço de entrega | [INFERÊNCIA] |
| LOGRCB / TIPOLOGRCB / COMPLEMCB / BAIRCB / CIDCB / UFCB / CEPCB | CHAR | sim | Conjunto paralelo de campos de endereço — provável endereço de cobrança ("CB") distinto do de entrega | [INFERÊNCIA] |
| GCIDRES | CHAR | sim | Código de cidade de residência (georreferenciado) | [INFERÊNCIA] |
| DATAPED | DATE | sim | Data do pedido | [INFERÊNCIA] |
| HORAPED | CHAR(8) | sim | Hora do pedido | [INFERÊNCIA] |
| DTENTREGA | DATE | sim | Data de entrega prevista/realizada | [INFERÊNCIA] |
| DTPREVCOL | DATE | sim | Data prevista de coleta | [INFERÊNCIA] |
| DTPREVTRAN | DATE | sim | Data prevista de transporte | [INFERÊNCIA] |
| DTPREINI | DATE | sim | Data de início de previsão | [INFERÊNCIA] |
| DTLANC | DATE | sim | Data de lançamento do registro | [INFERÊNCIA] |
| DTCONS | DATE | sim | Data de consolidação | [INFERÊNCIA] |
| DATCALC | DATE | sim | Data de cálculo (de prazo/frete) | [INFERÊNCIA] |
| DATACORTE | DATE | sim | Data de corte para processamento | [INFERÊNCIA] |
| HORACORTE | CHAR(5-8) | sim | Horário de corte | [INFERÊNCIA] |
| CDTPREVEXP | DATE | sim | Data prevista de expedição | [INFERÊNCIA] |
| DIASENT | NUMBER | sim | Dias para entrega | [INFERÊNCIA] |
| DIASTRAN | NUMBER | sim | Dias de transporte | [INFERÊNCIA] |
| TP_DIASENT | CHAR | sim | Tipo de contagem de dias de entrega (úteis/corridos) | [INFERÊNCIA] |
| DESCTPENTR | CHAR | sim | Descrição do tipo de entrega | [INFERÊNCIA] |
| STATUS | CHAR | sim | Status geral do pedido | [INFERÊNCIA] |
| SIT_RF | CHAR | sim | Situação de "Receita Federal"/regularidade fiscal do CPF | [INFERÊNCIA] |
| SITRFDESC | CHAR | sim | Descrição da situação RF | [INFERÊNCIA] |
| DTS_RF | DATE | sim | Data da consulta/situação RF | [INFERÊNCIA] |
| SITSUFR | CHAR | sim | Situação de inscrição SUFRAMA | [INFERÊNCIA] |
| SUFRAMA | CHAR | sim | Número de inscrição SUFRAMA (Zona Franca) | [INFERÊNCIA] |
| INCONS | LOGICAL | sim | `.T.` = registro com inconsistência pendente | cor_terrainhd.prg |
| DESCINCONS | CHAR | sim | Descrição da inconsistência detectada (usada para disparar rotinas de correção) | cor_terrainhd.prg |
| CODCF | CHAR | sim | Código do centro de fulfillment/CD de expedição | [INFERÊNCIA] |
| FIL_CROSS | CHAR(2) | sim | Filial de cross-docking | [INFERÊNCIA] |
| FIL_ESTOQ | CHAR(2) | sim | Filial de origem do estoque | [INFERÊNCIA] |
| FIL_OPLOG | CHAR(2) | sim | Filial de operação logística (quando diferente da emissora) | [INFERÊNCIA, mesmo padrão citado no consolidado para `FRSAID`] |
| FILAREPROC | CHAR(2) | sim | Filial para reprocessamento | [INFERÊNCIA] |
| CANAL | CHAR | sim | Canal de venda (site, marketplace, app, etc.) | [INFERÊNCIA] |
| CODTRANS | CHAR | sim | Código da transportadora | [INFERÊNCIA] |
| TRANSP | CHAR | sim | Nome/código da transportadora (variante) | [INFERÊNCIA] |
| TRSP_CROSS | CHAR | sim | Transportadora de cross-docking | [INFERÊNCIA] |
| CUSTOFRETE | NUMBER | sim | Custo do frete | [INFERÊNCIA] |
| FRETE | NUMBER | sim | Valor do frete cobrado do cliente | [INFERÊNCIA] |
| VRFRETCTB | NUMBER | sim | Valor de frete contábil | [INFERÊNCIA] |
| VLRTOT | NUMBER | sim | Valor total do pedido | [INFERÊNCIA] |
| MODVENDA | CHAR | sim | Modalidade de venda | [INFERÊNCIA] |
| TIPOVENDA | CHAR | sim | Tipo de venda | [INFERÊNCIA] |
| TIPO | CHAR | sim | Tipo do registro/pedido | [INFERÊNCIA] |
| TIPOATEND | CHAR | sim | Tipo de atendimento | [INFERÊNCIA] |
| MEIOPG / MEIOPG1-4 | CHAR | sim | Meio(s) de pagamento utilizados (até 4 formas) | [INFERÊNCIA] |
| FORMAPAG1-4 | CHAR | sim | Forma(s) de pagamento detalhada(s) (paralelo a `MEIOPG1-4`) | [INFERÊNCIA] |
| PGIVLR1-4 | NUMBER | sim | Valor de cada forma de pagamento | [INFERÊNCIA] |
| NUMFPAG | NUMBER | sim | Número de formas de pagamento utilizadas | [INFERÊNCIA] |
| PARCVIRT | NUMBER | sim | Número de parcelas (virtual/cartão) | [INFERÊNCIA] |
| PED_PARC | CHAR | sim | Indicador de pedido parcelado | [INFERÊNCIA] |
| NUM / NUMCB | CHAR/NUMBER | sim | Número do endereço (entrega / cobrança) | [INFERÊNCIA] |
| VENDEDOR | CHAR | sim | Código do vendedor | [INFERÊNCIA] |
| GERENTE | CHAR | sim | Código do gerente | [INFERÊNCIA] |
| PORC_COMIS | NUMBER | sim | Percentual de comissão | [INFERÊNCIA] |
| NOMEPARC | CHAR | sim | Nome do parceiro (marketplace) | [INFERÊNCIA] |
| IDPARCEIRO | CHAR | sim | Identificador do parceiro/marketplace | [INFERÊNCIA] |
| INTEGRADOR | CHAR | sim | Nome/código do integrador (plataforma técnica) | [INFERÊNCIA] |
| SISORIGEM | CHAR | sim | Sistema de origem do pedido | [INFERÊNCIA] |
| ATIV_ECOM | LOGICAL | sim | `.T.` = pedido de canal e-commerce ativo | [INFERÊNCIA] |
| CODLST | CHAR | sim | Código de lista/lote | [INFERÊNCIA] |
| CODTABOR | CHAR(2) | sim | Código de modalidade/tabela de origem (ex.: "CC"=Click&Collect, "TL"=Telemarketing) | findordertrack.prg |
| SUBTAB | CHAR | sim | Subtabela de preço | [INFERÊNCIA] |
| PERIODO / PERIODO_DE / PERIODO_AT | CHAR/DATE | sim | Período de referência do pedido/lote | [INFERÊNCIA] |
| PRAZO_BOLE | NUMBER | sim | Prazo do boleto (dias) | [INFERÊNCIA] |
| NUMPFPAG | — | — | (não confirmado) | — |
| CNAE | CHAR | sim | CNAE do cliente (pessoa jurídica) | [INFERÊNCIA] |
| SIMPLES | LOGICAL | sim | `.T.` = cliente optante pelo Simples Nacional | [INFERÊNCIA] |
| CB_TOTAL / CB_PREAUTO | NUMBER | sim | Valor total / pré-autorizado do cartão (cobrança "CB") | [INFERÊNCIA] |
| CTRL_PV | CHAR | sim | Controle de pedido de venda (vínculo com pedido físico GAN) | [INFERÊNCIA] |
| NPED | CHAR/NUMBER | sim | Número do pedido (variante/legado) | [INFERÊNCIA] |
| RESPRECEB | CHAR | sim | Responsável pelo recebimento na entrega | [INFERÊNCIA] |
| RTIPIMOCAD | CHAR | sim | Tipo de imóvel do cadastro (residencial/comercial) | [INFERÊNCIA] |
| RTIPIMOENT | CHAR | sim | Tipo de imóvel de entrega | [INFERÊNCIA] |
| RGRETIRA | CHAR | sim | RG de quem retira o produto (quando diferente do titular) | [INFERÊNCIA] |
| RECMAIL | CHAR/LOGICAL | sim | Indicador de recebimento de e-mail | [INFERÊNCIA] |
| RFSH_TOKEN | CHAR | sim | Token de integração (RFS/hotsite) | [INFERÊNCIA] |
| EMBRULHO | CHAR/LOGICAL | sim | Indicador de embrulho para presente | [INFERÊNCIA] |
| TROCAPACKP | CHAR/LOGICAL | sim | Indicador de troca de embalagem | [INFERÊNCIA] |
| TEMDEV | LOGICAL | sim | `.T.` = pedido com devolução associada | [INFERÊNCIA] |
| TEMGCVTEX | LOGICAL | sim | `.T.` = pedido com "GC" (gift card?) via VTEX | [INFERÊNCIA] |
| TIPCORREIO | CHAR | sim | Tipo de envio via Correios | [INFERÊNCIA] |
| TSMILE | CHAR/NUMBER | sim | Campo de programa de milhas/pontos (Smiles) | [INFERÊNCIA] |
| TX_AGENTE | NUMBER | sim | Taxa do agente/canal | [INFERÊNCIA] |
| TX_INTEGRA | NUMBER | sim | Taxa de integração | [INFERÊNCIA] |
| FORCA | CHAR/LOGICAL | sim | Indicador de "forçar" processamento | [INFERÊNCIA] |
| PRIORIZADO | LOGICAL | sim | `.T.` = pedido priorizado | [INFERÊNCIA] |
| STSIE_STG | CHAR | sim | Status de staging (fila de processamento) | [INFERÊNCIA] |
| STATUS | CHAR | sim | (repetido) status geral | — |
| PLANOPRIME | CHAR/LOGICAL | sim | Indicador de plano "Prime" | [INFERÊNCIA] |
| ID_HOTSITE / NOME_HOTSI | CHAR | sim | Identificador/nome do pedido no hotsite | [INFERÊNCIA] |
| ID_CONTRATO_TRADEUP / ID_TRADEUP / NOME_PLANO_TRADEUP / VALOR_PLANO_TRADEUP | CHAR/NUMBER | sim | Dados de contrato "Trade-up" (troca com desconto de produto usado) | [INFERÊNCIA] |
| ID_VOUCHER_TRADEUP / VALOR_VOUCHER_TRADEUP | CHAR/NUMBER | sim | Voucher de trade-up e valor associado | [INFERÊNCIA] |
| ID_ETIQUET | CHAR | sim | Identificador de etiqueta de expedição | [INFERÊNCIA] |
| IDRESERVA | CHAR | sim | Identificador de reserva de estoque | [INFERÊNCIA] |
| IDSHIPPING | CHAR | sim | Identificador de shipping (transportadora/rastreio) | [INFERÊNCIA] |
| AXBENEF | CHAR | sim | Código de benefício associado | [INFERÊNCIA] |
| COBSPED | CHAR/MEMO | sim | Observação do pedido | [INFERÊNCIA] |

### Relacionamentos

- `PEDIDO` → `TERRALIB.TPED` — cabeçalho ↔ itens do pedido digital
- `CPF` → `SCADGER` (cadastro geral de clientes) — usado em `cor_terrainhd.prg` para corrigir RG/telefone
- `CODTRANS`/`TRANSP` → cadastro de transportadora `[INFERÊNCIA]`
- `FIL_OPLOG` segue o mesmo padrão documentado no domínio fiscal para `FRSAID.FIL_OPLOG` (campo que
  **não existe** em `ERENT`, conforme correção registrada no consolidado de análises — atenção ao
  reaproveitar essa lógica para `TERRAINHD`)

### Rotinas .prg relevantes

- `cor_terrainhd.prg` — rotina de correção em lote de CPF/RG/telefone inconsistentes, comparando com
  `SCADGER`
- `api-order-srv.prg` / `api-credit.prg` — APIs de pedido/crédito que leem/gravam `TERRAINHD`
- `corretor_nfe.prg` — correção de dados para emissão de NFe a partir do pedido digital
- `ganlib2.prg`, `ganlib4.prg`, `ganlib5.prg`, `ganlib6.prg` — diversas integrações de fluxo de pedido
  digital com o pedido físico GAN

### Observações / Inferências assumidas

- Esta é a tabela com maior volume de campos não confirmados por leitura de código deste domínio (a
  imensa maioria dos 141 campos foi vista apenas como `TERRAINHD->CAMPO` em condições/atribuições sem
  contexto de negócio lido). A estrutura de negócio (pedido de e-commerce/hotsite) está bem confirmada;
  o tipo/precisão de cada campo individual não. Recomenda-se tratar esta tabela com cautela extra em
  qualquer reescrita — idealmente validar contra o dicionário de dados Oracle real, se disponível.
- Grupos de campos claramente pareados por sufixo/prefixo foram agrupados na mesma linha da tabela
  acima para reduzir redundância (ex. `MEIOPG1-4`, `FORMAPAG1-4`, `PGIVLR1-4`).

---

## FROMNOM

**Propósito de negócio:** Cabeçalho do **romaneio** de expedição/transporte — dados do motorista,
veículo, transportadora, volumes e valores do frete/seguro de uma carga expedida. Fecha o ciclo entre
a separação (WMS) e a saída física da mercadoria.

**Prefixo de campos:** `N`

**Chave de consulta / índice principal:**
- Ordem 1: `NEMP + NFIL + NROM` — confirmado por uso massivo e recorrente
  (`fromnom->(dbsetorder(1),dbseek(str(nfir,1)+ffir+str(n2,9)))`, comentário "Ajuste Romaneio"), e pelo
  índice recomendado no consolidado de análises legadas para outro domínio
  (`CREATE INDEX idx_fromnom_comp ON fromnom(nemp, nrom, nfil)`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NEMP | NUMBER(1) | não | Código da empresa — parte da chave | gan_1.prg |
| NFIL | CHAR(2) | não | Código da filial — parte da chave | gan_1.prg |
| NROM | NUMBER(9) | não | Número do romaneio — parte da chave | gan_1.prg |
| NDT | DATE | sim | Data do romaneio | [INFERÊNCIA] |
| NUSER | CHAR(10) | sim | Usuário que gerou/alterou o romaneio | [INFERÊNCIA] |
| NTRANSP | CHAR(6-7) | sim | Código da transportadora | email_tracking_entrega.prg |
| NPLACA | CHAR | sim | Placa do veículo | [INFERÊNCIA] |
| NMOT | CHAR | sim | Nome/código do motorista | [INFERÊNCIA] |
| NAJUDANTE1 | CHAR | sim | Nome/código do ajudante 1 | [INFERÊNCIA] |
| NAJUDANTE2 | CHAR | sim | Nome/código do ajudante 2 | [INFERÊNCIA] |
| NAJUDANTE3 | CHAR | sim | Nome/código do ajudante 3 | [INFERÊNCIA] |
| NVOL | NUMBER | sim | Quantidade de volumes do romaneio | [INFERÊNCIA] |
| NVR | NUMBER | sim | Valor total do romaneio (mercadoria) | [INFERÊNCIA] |
| NVRAV | NUMBER | sim | Valor do romaneio — variante ("avulso"/"à vista"?) | [INFERÊNCIA] |
| NSEG | NUMBER | sim | Valor do seguro da carga | [INFERÊNCIA] |
| NAVERB | CHAR/NUMBER | sim | Número de averbação do seguro | [INFERÊNCIA] |
| NCONSUMO | NUMBER | sim | Consumo (combustível?) associado ao trajeto | [INFERÊNCIA] |
| NCONF1 | CHAR | sim | Conferente 1 | [INFERÊNCIA] |
| NCONF2 | CHAR | sim | Conferente 2 | [INFERÊNCIA] |
| NCONF3 | CHAR | sim | Conferente 3 | [INFERÊNCIA] |
| NTIME | CHAR/NUMBER | sim | Tempo de viagem/carregamento | [INFERÊNCIA] |

### Relacionamentos

- `NEMP+NFIL+NROM` → `FROMPRE.REMP+RFIL+RROM` — vínculo com o pré-romaneio/agendamento de doca (WMS)
  que originou este romaneio
- `NTRANSP` → cadastro de transportadora (`SCADGER`) `[INFERÊNCIA]`
- Romaneio agrega N notas fiscais de saída (`FRSAID`) — vínculo indireto, fora do escopo deste domínio

### Rotinas .prg relevantes

- `gan_1.prg` — geração/ajuste de romaneio no fluxo de expedição ("Ajuste Romaneio", múltiplas
  ocorrências)
- `email_tracking_entrega.prg` — envio de e-mail de rastreamento usando dados do romaneio/transportadora
- `api-expedition.prg` — API de expedição
- `calcsubtrib.prg` — cálculo de substituição tributária no contexto de expedição
- `gan_23f.prg`, `gan_5d.prg` — telas de manutenção/emissão de romaneio
- `ganlib1.prg` — apoio a rotinas de romaneio

### Observações / Inferências assumidas

- A maioria dos campos de detalhe (motorista, ajudantes, seguro, conferentes) não teve leitura/atribuição
  direta localizada na amostra — documentados por convenção de nome dentro do contexto claramente
  identificado (romaneio de transporte).

---

## FROMPRE

**Propósito de negócio:** **Pré-romaneio** / agendamento de doca (integração com WMS) — etapa anterior
à geração do romaneio final (`FROMNOM`), usada para reservar janela de carregamento (doca, horário
início/fim) para um pedido/NF antes da expedição física.

**Prefixo de campos:** `R`

**Chave de consulta / índice principal:**
- Ordem 1: `REMP + RFIL + RROM` — confirmado por uso consistente
  (`FROMPRE->(DbSetOrder(1), DbSeek(Str(nEmpresa,1)+cFilial+Str(nRomaneio,6)))`).
- Ordem 2: `REMP + RFIL + RNF + RSERIE` — confirmado por comentário explícito
  (`frompre->(dbsetorder(2))     // str(remp,1)+rfil+str(rnf,6)+rserie`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REMP | NUMBER(1) | não | Código da empresa — parte da chave 1 | ganlib2.prg |
| RFIL | CHAR(2) | não | Código da filial — parte da chave 1 | ganlib2.prg |
| RROM | NUMBER(6) | não | Número do (pré-)romaneio — parte da chave 1 | ganlib2.prg |
| RNF | NUMBER(6) | sim | Número da nota fiscal — parte da chave 2 | ganlib2.prg |
| RSERIE | CHAR(2) | sim | Série da nota fiscal — parte da chave 2 | ganlib2.prg |
| RPED | CHAR/NUMBER | sim | Número do pedido associado | gan_1.prg |
| RCLI | CHAR | sim | Código do cliente | [INFERÊNCIA] |
| RTIPDOC | CHAR(2) | sim | Tipo de documento | [INFERÊNCIA] |
| RDOCA | CHAR | sim | Código/número da doca agendada | [INFERÊNCIA] |
| RDTETG | DATE | sim | Data prevista de entrega/etiquetagem | [INFERÊNCIA] |
| RHORAINI | CHAR(5-8) | sim | Horário de início da janela de carregamento | [INFERÊNCIA] |
| RHORAFIM | CHAR(5-8) | sim | Horário de fim da janela de carregamento | [INFERÊNCIA] |
| RPLACA | CHAR | sim | Placa do veículo agendado | [INFERÊNCIA] |
| RSEQ | NUMBER | sim | Sequencial do registro | [INFERÊNCIA] |
| RTAB | CHAR | sim | Tabela de preço/venda associada — FK `FCADTAB.TNUM` | [INFERÊNCIA] |
| RTERRITORI | CHAR | sim | Território/região de entrega | [INFERÊNCIA] |
| FIL_OPLOG | CHAR(2) | sim | Filial de operação logística (mesmo padrão de `FRSAID`/`TERRAINHD`) | [INFERÊNCIA] |
| SR_RECNO | NUMBER | sim | Coluna técnica de migração Oracle | [INFERÊNCIA] |

### Relacionamentos

- `REMP+RFIL+RROM` → `FROMNOM.NEMP+NFIL+NROM` — pré-romaneio antecede o romaneio final
- `REMP+RFIL+RNF+RSERIE` → `FRSAID.SEMP+SFIL+SNUMDOC+SSERIE` — vínculo com a nota fiscal de saída
  (domínio fiscal)
- `RTAB` → `FCADTAB.TNUM` `[INFERÊNCIA]`

### Rotinas .prg relevantes

- `cor_preromwms.prg` — manutenção/correção do pré-romaneio WMS (agendamento de doca)
- `ganlib2.prg` — múltiplas rotinas de vínculo pré-romaneio ↔ NF/pedido (linhas ~78985-82426)
- `gan_1.prg` — ajuste de pré-romaneio no fluxo operacional
- `gan_2.prg`, `ganlib3.prg`, `ganlib4.prg`, `ganlib5.prg`, `ganlib6.prg` — suporte diverso ao ciclo
  logístico de expedição

### Observações / Inferências assumidas

- `RDOCA`, `RHORAINI`, `RHORAFIM` fortemente sugerem agendamento de doca de carregamento (dock
  scheduling), mas não foram lidas atribuições diretas com valores de exemplo — classificação de
  propósito com alta confiança, tipos de campo com confiança menor.

---

## DETENT

**Propósito de negócio:** Detalhe (itens) de **nota fiscal de entrada recebida via EDI** — conferência
automática de recebimento de mercadoria a partir de arquivo eletrônico do fornecedor, antes da
liberação/conferência final (que gera `DETENTLIB`). Cada linha é um item de NF com alíquotas fiscais,
quantidades faturadas/devolvidas/bonificadas e valores.

**Prefixo de campos:** nenhum prefixo curto — nomes por extenso.

**Chave de consulta / índice principal:**
- Ordem 1: `CNPJ + NF + DTOS(DTEMISSAO) + STR(SEQNF,2)` — confirmado
  (`detent->(DbSetOrder(1), DbSeek(cabent->cnpj+cabent->nf+DtoS(cabent->dtemissao)+Str(cabent->seqnf,2)))`).
- Ordem 2: `CNPJ + PEDIDO + EAN` — confirmado por uso e validação de laço
  (`detent->(DbSetOrder(2),DbSeek(cForn+cpedido+cEAN))`, seguido de
  `detent->cnpj+detent->pedido+detent->ean == cForn+cpedido+cEAN`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CNPJ | CHAR(14) | não | CNPJ do fornecedor emissor da NF — parte da chave 1 | ganlib2.prg, edinfimp.prg |
| NF | CHAR/NUMBER | não | Número da nota fiscal — parte da chave 1 | ganlib2.prg |
| DTEMISSAO | DATE | não | Data de emissão da NF — parte da chave 1 | ganlib2.prg |
| SEQNF | NUMBER(2) | não | Sequencial do item dentro da NF — parte da chave 1 | ganlib2.prg |
| PEDIDO | CHAR | sim | Número do pedido de compra associado — parte da chave 2 | edinfimp.prg |
| EAN | CHAR(13-14) | sim | Código de barras EAN do item — parte da chave 2 | edinfimp.prg |
| DIGITADO | LOGICAL | sim | `.T.` = registro digitado manualmente (vs. importado via EDI) | [INFERÊNCIA] |
| CFOP | CHAR(4) | sim | CFOP da operação | [INFERÊNCIA] |
| QTDEFAT | NUMBER | sim | Quantidade faturada | edinfimp.prg |
| QTDEBONIF | NUMBER | sim | Quantidade bonificada | edinfimp.prg |
| QTDEDEV | NUMBER | sim | Quantidade devolvida | [INFERÊNCIA] |
| QTDEENT | NUMBER | sim | Quantidade efetivamente recebida/entrada | [INFERÊNCIA] |
| VRBRUTOUN | NUMBER | sim | Valor bruto unitário | edinfimp.prg |
| VRDESCONTO | NUMBER | sim | Valor de desconto | [INFERÊNCIA] |
| VRLIQUN | NUMBER | sim | Valor líquido unitário | edinfimp.prg |
| VRIPIUN | NUMBER | sim | Valor de IPI unitário | [INFERÊNCIA] |
| VRTOTLIQ | NUMBER | sim | Valor total líquido do item | [INFERÊNCIA] |
| ALIQICMS | NUMBER | sim | Alíquota de ICMS | edinfimp.prg |
| ALIQICMSS | NUMBER | sim | Alíquota de ICMS-ST | edinfimp.prg |
| ALIQICMSR | NUMBER | sim | Alíquota de ICMS reduzida | edinfimp.prg |
| ALIQICMSRD | NUMBER | sim | Alíquota de ICMS com redução (variante) | [INFERÊNCIA] |
| ALIQIPI | NUMBER | sim | Alíquota de IPI | edinfimp.prg |

### Relacionamentos

- `EAN` → `EPREEAN.PEANFH`/`PEANCLT` — vínculo de código de barras
- `CNPJ` → `SCADGER.RCOD` (fornecedor) `[INFERÊNCIA]`
- `CNPJ+NF+DTEMISSAO+SEQNF` → `ERENT` (nota fiscal de entrada, domínio fiscal) — vínculo lógico,
  não confirmado por FK direta lida

### Rotinas .prg relevantes

- `edinfimp.prg` — importação/conferência de nota fiscal de entrada via EDI (rotina principal de
  gravação em `DETENT`)
- `acertaqr.prg` — ajuste de dados de recebimento
- `gan_467.prg`, `gan_supply.prg` — telas de conferência/manutenção de recebimento
- `ganlib2.prg` — apoio a rotinas de recebimento (posicionamento por ordem 1)
- `libregime.prg` — regras de regime especial aplicadas ao recebimento
- `relst.prg` — relatórios de recebimento/conferência

### Observações / Inferências assumidas

- Campos de valor/quantidade sem leitura de atribuição direta (`VRDESCONTO`, `VRIPIUN`, `VRTOTLIQ`,
  `QTDEDEV`, `QTDEENT`, `ALIQICMSRD`) foram inferidos por nome e por analogia com os campos
  confirmados; alta confiança na existência do campo, confiança média no tipo/precisão exata.

---

## DETENTLIB

**Propósito de negócio:** Versão **liberada** (aprovada/conferida) de `DETENT` — mesmo layout de
negócio (item de NF de entrada), mas representando o item após o processo de liberação/conferência de
recebimento ("DC — no ato do recebimento", conforme comentário em `canc_dev.prg`). Contém campos
adicionais de ficha de conferência (`FICHA`), frete e motivo de ajuste/cancelamento.

**Prefixo de campos:** nenhum prefixo curto — nomes por extenso (mesmo padrão de `DETENT`).

**Chave de consulta / índice principal:**
- Ordem 1: `CNPJ + NF + DTOS(DTEMISSAO) + STR(SEQNF,2)` — mesmo padrão de `DETENT`, confirmado
  (`DETENTLIB->( dbSeek( entlib->cnpj + entlib->nf + dtos( entlib->dtemissao ) ...`).
- Ordem 2: `CNPJ + PADR(STR(PEDIDO,6),15) + EAN` — confirmado
  (`detentlib->( DbSetOrder(2), DbSeek( cCnpj+ PadR( AllTrim(Str(nNumPed,6)),15) +cEAN ) )`).
- Ordem 3: `PADR(PEDIDO,15)` (isolado, ou seguido de `EAN` em alguns pontos) — confirmado
  (`DETENTLIB->(DbSetOrder(3), Dbseek( padr( alltrim(Str(nNumPedSel,6)),15," ") ) )` e
  `DetEntLib->(dbsetorder(3),dbseek(PadR(cPedido_Aux,15)+cEAN))`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CNPJ | CHAR(14) | não | CNPJ do fornecedor — parte da chave 1 | canc_dev.prg |
| NF | CHAR/NUMBER | não | Número da NF — parte da chave 1 | canc_dev.prg |
| NSERIE | CHAR(2-3) | sim | Série da NF | [INFERÊNCIA] |
| NSERIECAP | CHAR | sim | Série "capa"/original (quando reemitida) | [INFERÊNCIA] |
| DTEMISSAO | DATE | não | Data de emissão da NF — parte da chave 1 | canc_dev.prg |
| SEQNF | NUMBER(2) | não | Sequencial do item — parte da chave 1 | canc_dev.prg |
| PEDIDO | CHAR(6, padded 15) | sim | Número do pedido de compra — parte das chaves 2/3 | expirar_pedidos.prg, gan_supply.prg |
| EAN | CHAR(13-14) | sim | Código de barras do item — parte da chave 2/3 | expirar_pedidos.prg |
| EANN | CHAR(13-14) | sim | Código de barras — variante (novo EAN?) | [INFERÊNCIA] |
| FICHA | CHAR/NUMBER | sim | Número da ficha de conferência/recebimento | [INFERÊNCIA] |
| FRETE | NUMBER | sim | Valor de frete do item | [INFERÊNCIA] |
| MOTIVO | CHAR | sim | Motivo de ajuste/cancelamento/divergência | [INFERÊNCIA] |
| DIGITADO | LOGICAL | sim | `.T.` = registro digitado manualmente | [INFERÊNCIA] |
| CFOP | CHAR(4) | sim | CFOP da operação | [INFERÊNCIA] |
| QTDEFAT | NUMBER | sim | Quantidade faturada | [INFERÊNCIA] |
| QTDEBONIF | NUMBER | sim | Quantidade bonificada | [INFERÊNCIA] |
| QTDEDEV | NUMBER | sim | Quantidade devolvida | [INFERÊNCIA] |
| QTDEDEV_AV | NUMBER | sim | Quantidade devolvida — variante ("avulsa"?) | [INFERÊNCIA] |
| QTDEENT | NUMBER | sim | Quantidade recebida | [INFERÊNCIA] |
| VRBRUTOUN | NUMBER | sim | Valor bruto unitário | [INFERÊNCIA] |
| VRDESCONTO | NUMBER | sim | Valor de desconto | [INFERÊNCIA] |
| VRLIQUN | NUMBER | sim | Valor líquido unitário | [INFERÊNCIA] |
| VRIPIUN | NUMBER | sim | Valor de IPI unitário | [INFERÊNCIA] |
| VRTOTLIQ | NUMBER | sim | Valor total líquido | [INFERÊNCIA] |
| ALIQICMS | NUMBER | sim | Alíquota de ICMS | [INFERÊNCIA] |
| ALIQICMSS | NUMBER | sim | Alíquota de ICMS-ST | [INFERÊNCIA] |
| ALIQICMSR | NUMBER | sim | Alíquota de ICMS reduzida | [INFERÊNCIA] |
| ALIQICMSRD | NUMBER | sim | Alíquota de ICMS com redução (variante) | [INFERÊNCIA] |
| ALIQIPI | NUMBER | sim | Alíquota de IPI | [INFERÊNCIA] |

### Relacionamentos

- Mesmo layout/relacionamentos de `DETENT` (ver acima) — `DETENTLIB` é o estágio "liberado" do
  mesmo fluxo de recebimento
- `EAN`/`EANN` → `EPREEAN.PEANFH`/`PEANCLT`

### Rotinas .prg relevantes

- `canc_dev.prg` — cancelamento de devolução, lê `DETENTLIB` no fluxo de controle DFe/ONR
- `expirar_pedidos.prg` — expiração de pedidos pendentes de recebimento
- `gan_supply.prg` — telas de conferência/liberação de recebimento (múltiplas ordens usadas)
- `gan_1.prg`, `gan_2.prg`, `ganlib1.prg`, `ganlib2.prg` — apoio ao fluxo de recebimento
- `acertaqr.prg` — ajuste de QR/conferência

### Observações / Inferências assumidas

- Estrutura assumida como equivalente à de `DETENT` por padrão de nomes idêntico entre as duas tabelas;
  campos exclusivos de `DETENTLIB` (`FICHA`, `FRETE`, `MOTIVO`, `NSERIE`, `NSERIECAP`, `EANN`,
  `QTDEDEV_AV`) não tiveram atribuição de valor lida diretamente — inferidos pelo nome.

---

## EPREEAN

**Propósito de negócio:** Tabela de **confirmação/conciliação de código de barras (EAN)** por produto —
compara o EAN informado pelo fornecedor/fábrica com o EAN coletado/confirmado pelo cliente ou pela
equipe de cadastro, com data e usuário de cada confirmação. Usada no processo de "Cadastro de Código de
Barras" (`cad_codbar.prg`).

**Prefixo de campos:** `P`

**Chave de consulta / índice principal:**
- Ordem 1: `PCOD` (código do produto/SKU) — confirmado por uso massivo
  (`epreean->(DbSeek(cSKU))`, `EpreEan->(dbSetOrder(1))` seguido de `SET ORDER TO 1` em `cad_codbar.prg`).
- Ordem 2: uso pontual sem contexto de composição capturado `[INFERÊNCIA]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PCOD | CHAR(14) | não | Código do produto (SKU, `MFAB+MCOD`) — chave | cad_codbar.prg, edifat.prg |
| PBARRA | CHAR(13-14) | sim | Código de barras cadastrado/padrão do produto | [INFERÊNCIA] |
| PEANFH | CHAR(13-14) | sim | EAN informado pela fábrica/fornecedor ("FH") | ficm_dtgrp.prg (uso cruzado), [INFERÊNCIA quanto a EPREEAN especificamente] |
| PEANCLT | CHAR(13-14) | sim | EAN confirmado/informado pelo cliente ("CLT") | [INFERÊNCIA] |
| PUSERFH | CHAR(10) | sim | Usuário que confirmou o EAN de fábrica | [INFERÊNCIA] |
| PUSERCLT | CHAR(10) | sim | Usuário que confirmou o EAN de cliente | [INFERÊNCIA] |
| PDTFH | DATE | sim | Data de confirmação do EAN de fábrica | [INFERÊNCIA] |
| PDTCLT | DATE | sim | Data de confirmação do EAN de cliente | [INFERÊNCIA] |
| PDTCLTT | DATE | sim | Data de confirmação do EAN de cliente — variante | [INFERÊNCIA] |
| PDIVERG | LOGICAL | sim | `.T.` = há divergência entre EANs cadastrado(s) | [INFERÊNCIA] |
| PTIPO | CHAR | sim | Tipo de registro/origem da confirmação | [INFERÊNCIA] |
| PVALID | LOGICAL | sim | `.T.` = EAN validado | [INFERÊNCIA] |
| PVLEMB | NUMBER | sim | Quantidade de itens por embalagem (para EAN de caixa/fardo) | [INFERÊNCIA] |
| PREETIQ | LOGICAL | sim | `.T.` = produto necessita reetiquetagem (EAN divergente) | [INFERÊNCIA] |
| SR_RECNO | NUMBER | sim | Coluna técnica de migração Oracle | [INFERÊNCIA] |

### Relacionamentos

- `PCOD` → `MAT.MFAB+MCOD` — EAN/código de barras é atributo do produto cadastrado em `MAT`
- Vínculo lógico com `DETENT.EAN`/`DETENTLIB.EAN` — conferência de recebimento usa o EAN confirmado
  aqui para identificar o produto

### Rotinas .prg relevantes

- `cad_codbar.prg` — rotina principal de cadastro/conferência de código de barras (usa `EPREEAN` e
  `ECADBAR`)
- `ean_coleta.prg` — coleta de EAN em loja/CD
- `ean_correio.prg` — coleta/confirmação de EAN via processo de correio/etiquetagem
- `edifat.prg` — faturamento EDI, valida EAN do item
- `gan_1.prg`, `gan_2.prg`, `gan_467.prg`, `ganlib1.prg` — diversas consultas de EAN por produto

### Observações / Inferências assumidas

- A distinção exata entre `PEANFH` (fábrica) e `PEANCLT` (cliente) é inferida pelo sufixo do nome do
  campo e pelo padrão geral de "confirmação de EAN" observado no fluxo `cad_codbar.prg`/`ElimPreValid`;
  não foi lida uma atribuição explícita que descrevesse a regra de negócio de forma textual.

---

## FICM_EXC

**Propósito de negócio:** Regras de **exceção de ICMS** por produto (ou grupo/característica de
produto, via `ECOD`) e UF — margem de valor agregado (MVA/pauta), base de cálculo, alíquotas
interestaduais/internas, FCP (Fundo de Combate à Pobreza) e dados de portaria/benefício fiscal. Usada
no cálculo de substituição tributária e emissão de NF complementar.

**Prefixo de campos:** `E`

**Chave de consulta / índice principal:**
- Ordem 1: `ECOD (14) + EUF` — confirmado por uso consistente
  (`ficm_exc->(DbSeek(PadR(cCodProduto,14)+cUF))`, e variante usando `RSCOD`/`RSCODORIG` (código do
  produto vindo do documento) `+ UF`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ECOD | CHAR(14) | não | Código do produto (ou agrupador fiscal) — parte da chave | cancela_orm.prg, emiss_nfcompl.prg |
| EUF | CHAR(2) | não | UF de destino/aplicação da regra — parte da chave | cancela_orm.prg, emiss_nfcompl.prg |
| ECODBENEF | CHAR | sim | Código do benefício fiscal aplicável | [INFERÊNCIA] |
| EPORTARIA | CHAR | sim | Número/identificação da portaria que ampara o benefício/regra | [INFERÊNCIA] |
| EDT_VIG | DATE | sim | Data de vigência da regra | [INFERÊNCIA] |
| EAPROV | LOGICAL | sim | `.T.` = regra aprovada | [INFERÊNCIA] |
| ETRIBICM | CHAR | sim | Tipo de tributação de ICMS aplicável | [INFERÊNCIA] |
| ESUBTRIB | CHAR/LOGICAL | sim | Indicador de substituição tributária | [INFERÊNCIA] |
| EICM | NUMBER | sim | Alíquota de ICMS aplicada | ganlib2.prg (contexto de cálculo, uso cruzado com MAT) |
| EICMS_RE | NUMBER | sim | Alíquota de ICMS reduzida | [INFERÊNCIA] |
| EICMSST_RE | NUMBER | sim | Alíquota de ICMS-ST reduzida | [INFERÊNCIA] |
| EBC | NUMBER | sim | Base de cálculo (percentual) — usada em `((pmerc*(1+ipi))*(1+ficm_exc->emarg/100))` | emiss_nfcompl.prg |
| EBC_7 | NUMBER | sim | Base de cálculo — alíquota interestadual 7% | [INFERÊNCIA] |
| EBC_12 | NUMBER | sim | Base de cálculo — alíquota interestadual 12% | [INFERÊNCIA] |
| EMARG | NUMBER | sim | Margem de valor agregado (MVA) padrão | emiss_nfcompl.prg |
| EMARG_A | NUMBER | sim | Margem — variante "ajustada" | [INFERÊNCIA] |
| EMARG_ES | NUMBER | sim | Margem — variante específica por estado | [INFERÊNCIA] |
| EALICMSAES | NUMBER | sim | Alíquota de ICMS "AES" (contexto não plenamente confirmado) | [INFERÊNCIA] |
| ENE / ENEAT | NUMBER | sim | Percentual "NE" (Nordeste?) padrão / atualizado | [INFERÊNCIA] |
| EIVAAT / EIVAADIC / EIVAADICAT | NUMBER | sim | Índice de Valor Agregado (IVA) e variantes atualizadas/adicionais | [INFERÊNCIA] |
| ECLINTER / ECLINTERSU | NUMBER | sim | Alíquota interestadual / interestadual-sul | [INFERÊNCIA] |
| ECLINTRA / ECLINTRAAT | NUMBER | sim | Alíquota intra-estadual / intra-estadual atualizada | [INFERÊNCIA] |
| ECLINTR_AT | NUMBER | sim | Alíquota intra atualizada (variante) | [INFERÊNCIA] |
| ECLINTATNE / ECLINTATSU | NUMBER | sim | Alíquota interna atualizada — Nordeste / Sul | [INFERÊNCIA] |
| ECLBC_AT | NUMBER | sim | Base de cálculo atualizada | [INFERÊNCIA] |
| EENTBC_AT | NUMBER | sim | Base de cálculo de entrada atualizada | [INFERÊNCIA] |
| ECP_INTE / ECP_INTR_I / ECP_INTR_N | NUMBER | sim | Percentuais de "CP" (contribuição? complemento?) interestadual/intra inicial/normal | [INFERÊNCIA] |
| EEMPSUL / EEMPSULAT | CHAR/LOGICAL | sim | Indicador de regra específica região Sul / atualizada | [INFERÊNCIA] |
| EFECP | NUMBER | sim | Indicador/valor de FECP (Fundo Estadual de Combate à Pobreza) | [INFERÊNCIA] |
| EFCPINTRAT | NUMBER | sim | FCP intra-estadual atualizado | [INFERÊNCIA] |
| EFCPNE_AT | NUMBER | sim | FCP Nordeste atualizado | [INFERÊNCIA] |
| EFCPS_AT | NUMBER | sim | FCP Sul atualizado | [INFERÊNCIA] |
| EFCPSUL_AT | NUMBER | sim | FCP Sul — variante atualizada | [INFERÊNCIA] |
| ETP_FECP | CHAR | sim | Tipo de FECP aplicável | [INFERÊNCIA] |
| EUSER | CHAR(10) | sim | Usuário responsável pela última manutenção da regra | [INFERÊNCIA] |

### Relacionamentos

- `ECOD` → `MAT.MFAB+MCOD` (ou agrupador fiscal de produto) `[INFERÊNCIA]`
- `EUF` → UF de destino da operação
- Estrutura irmã de `FICM_DTGRP` (mesma finalidade, versão "com vigência de datas por grupo")

### Rotinas .prg relevantes

- `emiss_nfcompl.prg` / `emiss_nfcompl_new.prg` — emissão de NF complementar de ICMS-ST usando `EMARG`/`EBC`
- `cancela_orm.prg` — cancelamento de ordem/romaneio, reposiciona `FICM_EXC` por produto+UF
- `calcsubtrib.prg` — cálculo de substituição tributária
- `duas_calc_icmspro.prg` — cálculo de ICMS-Pró (regime especial)
- `bi_relatorio_coleta.prg`, `bi_relatorio_estoque.prg` — relatórios de BI com dados fiscais de produto
- `carga_ora.prg`, `encargos.prg` — cargas/encargos fiscais relacionados

### Observações / Inferências assumidas

- Este é um domínio de regras fiscais de ICMS altamente especializado (substituição tributária,
  FCP, MVA por UF); a maioria dos ~45 campos não teve atribuição lida diretamente nesta análise —
  nomenclatura interpretada com base em terminologia fiscal brasileira padrão (ICMS-ST, FCP, IVA/MVA).
  Recomenda-se validação com a área fiscal antes de qualquer reimplementação.

---

## FICM_DTGRP

**Propósito de negócio:** Estrutura irmã de `FICM_EXC` — regras de exceção/substituição tributária de
ICMS **agrupadas por código e com vigência explícita** (`NDT_VIGINI`/`NDT_VIGFIM`), permitindo manter
histórico de alíquotas/margens que mudam ao longo do tempo para o mesmo grupo de produto. Inclui também
campos de PIS/COFINS (`ALIQ_PIS`, `ALIQ_COF`, `IMUNE_PISC`, `ADIF_PISC`, `AZERO_PISC`), ausentes em
`FICM_EXC`.

**Prefixo de campos:** `N`

**Chave de consulta / índice principal:**
- Ordem 1: `STR(NCOD, 6)` — confirmado
  (`ficm_dtgrp->(dBSeek(Str(nCod,6)))`, `FICM_DTGRP->(DbSeek(str(efhprod->hcodexc,6)))`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NCOD | NUMBER(6) | não | Código do grupo/exceção — chave (equivale a `MAT`/`EFHPROD.HCODEXC`/`MAT.MCODEXC`) | ficm_dtgrp.prg (uso), efhprod->hcodexc |
| NDT_VIGINI | DATE | sim | Data de início de vigência da regra | [INFERÊNCIA] |
| NDT_VIGFIM | DATE | sim | Data de fim de vigência da regra | [INFERÊNCIA] |
| NCODBENEF | CHAR | sim | Código do benefício fiscal | [INFERÊNCIA] |
| NPORTARIA | CHAR | sim | Número/identificação da portaria | [INFERÊNCIA] |
| NAPROV | LOGICAL | sim | `.T.` = regra aprovada | [INFERÊNCIA] |
| NTRIBICM | CHAR | sim | Tipo de tributação de ICMS | [INFERÊNCIA] |
| NSUBTRIB | CHAR/LOGICAL | sim | Indicador de substituição tributária | [INFERÊNCIA] |
| NUF | CHAR(2) | sim | UF de aplicação da regra | [INFERÊNCIA] |
| NICM | NUMBER | sim | Alíquota de ICMS | [INFERÊNCIA] |
| NICMS_RE | NUMBER | sim | Alíquota de ICMS reduzida | [INFERÊNCIA] |
| NICMSST_RE | NUMBER | sim | Alíquota de ICMS-ST reduzida | [INFERÊNCIA] |
| NBC | NUMBER | sim | Base de cálculo (percentual) | [INFERÊNCIA] |
| NBC_7 | NUMBER | sim | Base de cálculo — alíquota 7% | [INFERÊNCIA] |
| NBC_12 | NUMBER | sim | Base de cálculo — alíquota 12% | [INFERÊNCIA] |
| NMARG | NUMBER | sim | Margem de valor agregado (MVA) padrão | [INFERÊNCIA] |
| NMARG_A | NUMBER | sim | Margem ajustada | [INFERÊNCIA] |
| NMARG_ES | NUMBER | sim | Margem específica por estado | [INFERÊNCIA] |
| NALICMSAES | NUMBER | sim | Alíquota de ICMS "AES" | [INFERÊNCIA] |
| NNE / NNEAT | NUMBER | sim | Percentual "NE" padrão / atualizado | [INFERÊNCIA] |
| NIVAAT / NIVAADIC / NIVAADICAT | NUMBER | sim | IVA e variantes atualizadas/adicionais | [INFERÊNCIA] |
| NCLINTER / NCLINTERSU | NUMBER | sim | Alíquota interestadual / interestadual-sul | [INFERÊNCIA] |
| NCLINTRA / NCLINTRAAT | NUMBER | sim | Alíquota intra-estadual / atualizada | [INFERÊNCIA] |
| NCLINTR_AT | NUMBER | sim | Alíquota intra atualizada (variante) | [INFERÊNCIA] |
| NCLINTATNE / NCLINTATSU | NUMBER | sim | Alíquota interna atualizada — Nordeste / Sul | [INFERÊNCIA] |
| NCLBC_AT | NUMBER | sim | Base de cálculo atualizada | [INFERÊNCIA] |
| NENTBC_AT | NUMBER | sim | Base de cálculo de entrada atualizada | [INFERÊNCIA] |
| NCP_INTE / NCP_INTR_I / NCP_INTR_N | NUMBER | sim | Percentuais "CP" interestadual/intra inicial/normal | [INFERÊNCIA] |
| NEMPSUL / NEMPSULAT | CHAR/LOGICAL | sim | Indicador de regra região Sul / atualizada | [INFERÊNCIA] |
| NFECP | NUMBER | sim | Indicador/valor de FECP | [INFERÊNCIA] |
| NFCPINTRAT | NUMBER | sim | FCP intra-estadual atualizado | [INFERÊNCIA] |
| NFCPNE_AT | NUMBER | sim | FCP Nordeste atualizado | [INFERÊNCIA] |
| NFCPS_AT | NUMBER | sim | FCP Sul atualizado | [INFERÊNCIA] |
| NFCPSUL_AT | NUMBER | sim | FCP Sul — variante atualizada | [INFERÊNCIA] |
| NTP_FECP | CHAR | sim | Tipo de FECP aplicável | [INFERÊNCIA] |
| NMSG_AT | CHAR/MEMO | sim | Mensagem/observação atualizada | [INFERÊNCIA] |
| ALIQ_PIS | NUMBER | sim | Alíquota de PIS | [INFERÊNCIA] |
| ALIQ_COF | NUMBER | sim | Alíquota de COFINS | [INFERÊNCIA] |
| IMUNE_PISC | LOGICAL | sim | `.T.` = produto imune de PIS/COFINS | [INFERÊNCIA] |
| ADIF_PISC | CHAR/LOGICAL | sim | Indicador de alíquota diferenciada de PIS/COFINS | [INFERÊNCIA] |
| AZERO_PISC | LOGICAL | sim | `.T.` = alíquota zero de PIS/COFINS | [INFERÊNCIA] |
| NUSER | CHAR(10) | sim | Usuário responsável pela última manutenção | [INFERÊNCIA] |

### Relacionamentos

- `NCOD` → `MAT.MCODEXC` / `EFHPROD.HCODEXC` — código de exceção fiscal do produto/grupo
- Estrutura irmã de `FICM_EXC` (mesmo domínio de regras, com controle de vigência por data)

### Rotinas .prg relevantes

- `regrastrib.prg` — motor de regras de tributação, provável ponto central de leitura de `FICM_DTGRP`
- `manncm.prg` — manutenção de NCM associada a regras fiscais
- `rel_comparacao_systax.prg` — comparação com base fiscal externa (Systax)
- `gan_1.prg`, `ganlib3.prg`, `ganlib4.prg` — apoio a cálculo fiscal no fluxo de venda/compra
- `lib_m1.prg` — regras fiscais no contexto do canal "M1"

### Observações / Inferências assumidas

- Estrutura de campos assumida como altamente similar a `FICM_EXC` dado o padrão de nomenclatura quase
  idêntico (troca de prefixo `E`→`N`), acrescida dos campos de PIS/COFINS exclusivos. Nenhum dos campos
  específicos teve atribuição de valor lida diretamente nesta análise (apenas presença via grep de
  aliases) — todos marcados `[INFERÊNCIA]` quanto a tipo/descrição exata.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    MAT ||--o{ EPRODUT : "MPROD = PCOD (tipo/classificacao)"
    MAT }o--|| ELINHA : "MLINHA = NCOD (linha de produto)"
    MAT ||--o{ PRODSERV : "MFAB+MCOD = CODPRODUTO (servicos vinculados)"
    MAT ||--o| EPREEAN : "MFAB+MCOD = PCOD (EAN/codigo de barras)"
    MAT ||--o{ FICM_EXC : "MFAB+MCOD = ECOD (regra fiscal ICMS por UF)"
    MAT ||--o{ FICM_DTGRP : "MCODEXC = NCOD (regra fiscal ICMS com vigencia)"
    MAT ||--o{ DETENT : "MFAB+MCOD ~ EAN (indireto via EPREEAN, conferencia recebimento)"
    MAT ||--o{ DETENTLIB : "MFAB+MCOD ~ EAN (indireto via EPREEAN)"
    MAT }o--o{ TERRALIB : "MFAB+MCOD = TCOD (item de pedido digital) [INFERENCIA]"

    EPREEAN }o--o{ DETENT : "PEANFH/PEANCLT = EAN"
    EPREEAN }o--o{ DETENTLIB : "PEANFH/PEANCLT = EAN"

    FCADTAB ||--o{ TERRALIB : "TNUM = TTAB (tabela de preco aplicada) [INFERENCIA]"
    FCADTAB ||--o{ FROMPRE : "TNUM = RTAB [INFERENCIA]"

    TERRAINHD ||--o{ TERRALIB : "PEDIDO = TPED (cabecalho -> itens do pedido digital)"

    FROMPRE ||--o| FROMNOM : "REMP+RFIL+RROM = NEMP+NFIL+NROM (pre-romaneio -> romaneio)"

    EREDV }o--o{ MAT : "DVCOD = MFAB+MCOD [INFERENCIA]"

    DETENT ||--o{ DETENTLIB : "mesmo layout de negocio (item NF entrada: bruto -> liberado)"

    ECIDENT ||--o{ TERRAINHD : "relacao logica de prazo de entrega por cidade (sem FK direta)"

    FCADCEL }o--o{ MAT : "vinculo logico produto x plano celular (sem FK direta) [INFERENCIA]"
```
