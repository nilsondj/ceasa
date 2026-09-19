# Domínio: Integrações Externas (EATEC, SAP, CRM, Correios), RH e Tabelas Diversas

> Documento reconstruído por engenharia reversa do código-fonte xHarbour/Harbour (sistema GAN, AIX, Oracle).
> Não existe DDL centralizado — os tipos e nullability são **inferidos** do uso (`ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, `Str()`/`DToS()`/`CToD()`, comparações literais).
> Fonte primária consultada: `docs-claude/appendix/_consolidado_analises_legadas.md` (só continha material validado para `EXTPESQ`, via a análise de `agendaext.prg`/`extdados.prg`). Para as demais 22 tabelas não havia análise prévia consolidada — os dados abaixo vêm de grep exaustivo direto no código-fonte (`*.prg` na raiz de `gan2`, ~1436 arquivos) e do arquivo auxiliar `docs-claude/appendix/inventario_completo_work_areas.txt` (contagem de uso de work areas).
> Convenções de tipo: `C(n)` = caractere fixo, `N(p,s)` = numérico, `D` = data (CTOD/DTOS), `L` = lógico (.T./.F.).

---

## EATEC
**Propósito de negócio:** Ficha de Assistência Técnica (RMA) — controla o ciclo de vida de produtos enviados para conserto/triagem/garantia junto a fabricantes/assistências técnicas autorizadas: recebimento do cliente, envio ao fornecedor/AT, retorno, laudo técnico, devolução ao cliente ou descarte/doação. É a tabela mais referenciada do domínio (875 ocorrências de `EATEC->` em 27 arquivos).
**Prefixo de campos:** `a` (Assistência Técnica)
**Chave de consulta / índice principal:** Order(1) = `MFAB+MCOD` (código produto, `cCodProduto`) `+ NSERIE` (número de série) — `eatec->(DbSetOrder(1), DbSeek(cCodProduto+cSerie))`. Order(2) = `STR(ANUM_FICHA,10)` (número da ficha) — usado para localizar a ficha a partir de `EATEC_LOG->ANUM_FICHA`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| AEMP | N(1) | Não | Empresa | manut_eatec.prg |
| AFIL | C(2) | Não | Filial | manut_eatec.prg |
| ANUM_FICHA | N(10) | Não | Número sequencial da ficha (chave order 2) | manut_eatec.prg, gan_1.prg |
| ACOD | N | Não | Código do produto/item (parte da chave order 1, combinado com fabricante) | manut_eatec.prg |
| ANSERIE | C | Sim | Número de série do produto (parte da chave order 1) | manut_eatec.prg |
| ACLI | C | Sim | Código do cliente (SCADGER) | manut_eatec.prg |
| AFOR | C | Sim | Código do fornecedor/assistência técnica (SCADFOR) [INFERÊNCIA] | manut_eatec.prg |
| ATELCLI | C | Sim | Telefone do cliente | manut_eatec.prg |
| ATELFOR | C | Sim | Telefone do fornecedor/AT | manut_eatec.prg |
| AST_FICHA | C(1-2) | Não | Status da ficha (fluxo de estados) [INFERÊNCIA — valores não confirmados no grep] | manut_eatec.prg, eatec_log |
| ASTATUS | C | Sim | Status complementar (garantia/orçamento) [INFERÊNCIA] | manut_eatec.prg |
| ATIPODOC | C | Sim | Tipo de documento associado (NF de origem) | manut_eatec.prg |
| AFLAG | C | Sim | Flag de controle diverso | manut_eatec.prg |
| APOSICAO | C/N | Sim | Posição/localização física do item | manut_eatec.prg |
| AVL_PROD | N(p,2) | Sim | Valor do produto (usado em `Str()`) | manut_eatec.prg |
| AAVALIA | C/N | Sim | Valor de avaliação/laudo | manut_eatec.prg |
| ALAUDO | C | Sim | Texto/código do laudo técnico | manut_eatec.prg |
| ATRIAGEM | C | Sim | Resultado da triagem inicial | manut_eatec.prg |
| ATRIAGEM2 | C | Sim | Resultado da 2ª triagem | manut_eatec.prg |
| ACLASS_TRI | N | Sim | Classificação da triagem (usado em `Str()`, referencia EATEC_CL) | manut_eatec.prg |
| ACLASS_TR2 | N | Sim | Classificação da 2ª triagem | manut_eatec.prg |
| ALOGIN_TRI | C | Sim | Usuário que fez a triagem | manut_eatec.prg |
| ALOGIN_TR2 | C | Sim | Usuário que fez a 2ª triagem | manut_eatec.prg |
| AOBS1_TRI / AOBS2_TRI | C | Sim | Observações da triagem | manut_eatec.prg |
| AOBS1_TRI2 / AOBS2_TRI2 | C | Sim | Observações da 2ª triagem | manut_eatec.prg |
| ADT_TRI / AHR_TRI | D / C | Sim | Data/hora da triagem (`dtos(eatec->adt_tr...)`) | manut_eatec.prg |
| ADT_TRI2 / AHR_TRI2 | D / C | Sim | Data/hora da 2ª triagem | manut_eatec.prg |
| ADT_FICHA | D | Sim | Data de abertura da ficha | manut_eatec.prg |
| ADT_ENV / ANF_ENV | D / N | Sim | Data/NF de envio ao fornecedor/AT | manut_eatec.prg |
| ADT_RET / ANF_RET | D / N | Sim | Data/NF de retorno do fornecedor/AT | manut_eatec.prg |
| ADT_DEV / ANF_DEV | D / N | Sim | Data/NF de devolução ao cliente | manut_eatec.prg |
| ADT_ORI / ANF_ORI | D / N | Sim | Data/NF de origem da venda (`Str(eatec->anf_ori...)`) | manut_eatec.prg |
| ADT_TQ / ANF_TQ | D / N | Sim | Data/NF (troca?) [INFERÊNCIA] | manut_eatec.prg |
| ADT_TR / ANF_TR | D / N | Sim | Data/NF de transferência | manut_eatec.prg |
| ADT_SAID | D | Sim | Data de saída | manut_eatec.prg |
| ADTDEST / AHR_DEST | D / C | Sim | Data/hora de destinação final | manut_eatec.prg |
| ADEF1..ADEF4 | C | Sim | Códigos de defeito reportado (até 4) | manut_eatec.prg |
| AMOTIVO | C | Sim | Motivo do encaminhamento/recusa | manut_eatec.prg |
| MOTIVNDOA | C | Sim | Motivo de não-doação | manut_eatec.prg |
| ADOASAC | C/L | Sim | Indicador de doação (SAC) | manut_eatec.prg |
| APROTDOA | C | Sim | Protocolo de doação | manut_eatec.prg |
| ANORMAL | C/L | Sim | Indicador de fluxo normal | manut_eatec.prg |
| ANGER | C | Sim | Usuário/gerência responsável [INFERÊNCIA] | manut_eatec.prg |
| AUSER / AUSER2 | C | Sim | Usuário de inclusão / usuário de alteração | manut_eatec.prg |
| ALOGIN_SAI | C | Sim | Usuário que deu saída | manut_eatec.prg |
| AQUEMPAGA | C | Sim | Responsável pelo custeio do conserto (cliente/garantia/loja) | manut_eatec.prg |
| ACUSTRLQ | N(p,2) | Sim | Custo de troca/reposição líquido [INFERÊNCIA] | manut_eatec.prg |
| ACVEND | C/N | Sim | Código do vendedor | manut_eatec.prg |
| AREMITO / AREM_FL | N / C | Sim | Número/filial do remito de transporte (ERENT) | manut_eatec.prg |
| ARUA_ORI | C | Sim | Rua/posição de origem no depósito | manut_eatec.prg |
| ABOX_ORI | C | Sim | Box de origem no depósito | manut_eatec.prg |
| AFIL_ORI | C | Sim | Filial de origem | manut_eatec.prg |
| NSERIE_ORI | C | Sim | Número de série de origem (produto trocado) | manut_eatec.prg |
| AVRMOD / AVRPEC | N(p,2) | Sim | Valor mão de obra / valor peça | manut_eatec.prg |
| AVIA_ETQ | N | Sim | Via de impressão de etiqueta (`Str(eatec->avia_etq...)`) | manut_eatec.prg |
| ANUM_FICHA (ant.) / FICHA_ANT | N(10) | Sim | Número da ficha anterior (encadeamento de fichas) | manut_eatec.prg |
| FICHA_ENC | N(10) | Sim | Número da ficha de encerramento | manut_eatec.prg |
| CODSAID | C/N | Sim | Código de saída relacionado | manut_eatec.prg |

### Relacionamentos
- `EATEC->ACOD + EATEC->ANSERIE` → `MAT.MFAB+MFAB.MCOD` (via `cCodProduto`) — produto cadastrado
- `EATEC->ACLI` → `SCADGER.RCOD` — cliente
- `EATEC->ANUM_FICHA` → `EATEC_LOG.ANUM_FICHA` — log de eventos da ficha
- `EATEC->ANUM_FICHA` → `EATEC_R.ANUM_FICHA` — versão "arquivada"/replicada da ficha
- `EATEC->AREMITO+AREM_FL` → `ERENT` — remito de transporte associado
- `EATEC->ACLASS_TRI` → `EATEC_CL` (tabela de classificação de triagem, fora do escopo deste documento) — `eatec_cl->(dbSeek(str(aclass_tri,2)+"TR"))`
- `EFICHATR->FICHA_TEC` → `EATEC.ANUM_FICHA` — ficha técnica de triagem WMS vinculada

### Rotinas .prg relevantes
- `manut_eatec.prg` — CRUD principal da ficha de assistência técnica (abertura, triagem, envio/retorno, devolução)
- `import_ficha.prg` — importação de fichas (arquivo externo/lote)
- `inv_ficha.prg` / `inv_nserie.prg` — inventário de fichas / inventário por número de série
- `alt_ficha.prg` — alteração de ficha
- `del_ficha.prg` — exclusão de ficha
- `dupl_ficha.prg` — duplicação de ficha
- `etiqfichaenc.prg` — impressão de etiqueta de ficha encerrada
- `canc_dev.prg` — cancelamento de devolução (verifica evento 17 do log da ficha)

### Observações / Inferências assumidas
- `EATEC` é claramente distinta de `EATEC_R`, que replica um subconjunto dos campos (provável histórico/arquivamento de fichas encerradas — mesma chave `ANUM_FICHA`, mesmo padrão de busca `cCodProduto+cSerie`).
- Não foi possível confirmar a lista fechada de valores de `AST_FICHA`/`ASTATUS` apenas via grep de literais; o campo claramente governa um fluxo de estados (aberta → triagem → enviada → retornada → devolvida/encerrada).
- Existe uma tabela relacionada `EATEC_CL` (classificação de triagem) fora do escopo solicitado — mencionada aqui apenas como referência de relacionamento.

---

## EATEC_LOG
**Propósito de negócio:** Log de eventos/mudanças de status da ficha de assistência técnica (EATEC) — trilha de auditoria de cada troca de status com datas/horas de início e fim e usuário responsável.
**Prefixo de campos:** `a`
**Chave de consulta / índice principal:** Order(2) = chave composta por documento (`cKeyDoc`) — `eatec_log->(DbSetOrder(2), DbSeek(cKeyDoc))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| AEMP | N(1) | Não | Empresa | gan_1.prg |
| AFIL | C(2) | Não | Filial | gan_1.prg |
| ANUM_FICHA | N(10) | Não | Número da ficha (FK para EATEC) | gan_1.prg, canc_dev.prg |
| ASEQ_LOG | N | Não | Sequência do evento de log | gan_1.prg |
| AEV_FICHA | N | Não | Código do evento (ex.: 17 = evento verificado em `canc_dev.prg`) | canc_dev.prg |
| AST_FICHA | C | Sim | Status resultante do evento | gan_1.prg |
| ATIPDOC | C | Sim | Tipo de documento vinculado ao evento | gan_1.prg |
| ANUMDOC | N/C | Sim | Número do documento vinculado | gan_1.prg |
| ASERIE | C | Sim | Série do documento vinculado | gan_1.prg |
| ADT_INI / AHR_INI | D / C | Sim | Data/hora de início do evento | gan_1.prg |
| ADT_FIM / AHR_FIM | D / C | Sim | Data/hora de fim do evento | gan_1.prg |
| AUSER_INI | C | Sim | Usuário que iniciou o evento | gan_1.prg |
| AUSER_FIM | C | Sim | Usuário que encerrou o evento | gan_1.prg |
| AOBS | C | Sim | Observação livre do evento | gan_1.prg |

### Relacionamentos
- `EATEC_LOG->ANUM_FICHA` → `EATEC.ANUM_FICHA` (order 2) — ficha original
- `EATEC_LOG->ANUM_FICHA` → `EATEC_R.ANUM_FICHA` — ficha arquivada (fallback quando não encontrada em EATEC)

### Rotinas .prg relevantes
- `gan_1.prg` — grava eventos de log durante o fluxo de estoque/triagem
- `canc_dev.prg` — consulta o log para validar evento 17 (provável "devolução concluída") antes de permitir cancelamento

### Observações / Inferências assumidas
- O significado exato dos códigos numéricos de `AEV_FICHA` não está documentado em comentários; apenas o valor `17` foi confirmado em uso real (`canc_dev.prg`).

---

## EATEC_R
**Propósito de negócio:** Espelho/arquivo histórico da ficha de assistência técnica (EATEC) — mesma estrutura reduzida, usada como fallback de consulta quando a ficha já não está mais na tabela corrente `EATEC` (fichas encerradas/arquivadas). [INFERÊNCIA baseada no padrão consistente de "if eatec->seek ... elseif eatec_r->seek..."]
**Prefixo de campos:** `a`
**Chave de consulta / índice principal:** Order(1) = `MFAB+MCOD+NSERIE` (igual a EATEC); Order(2) = `STR(ANUM_FICHA,10)`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| AEMP / AFIL | N(1)/C(2) | Não | Empresa/Filial | manut_eatec.prg |
| ANUM_FICHA | N(10) | Não | Número da ficha | manut_eatec.prg |
| ACOD / ANSERIE | N / C | Sim | Produto/série (chave order 1) | manut_eatec.prg |
| AFOR | C | Sim | Fornecedor/AT | manut_eatec.prg |
| AST_FICHA / ASTATUS | C | Sim | Status da ficha | manut_eatec.prg |
| ATIPODOC | C | Sim | Tipo de documento | manut_eatec.prg |
| ACLASS_TRI | N | Sim | Classificação da triagem | manut_eatec.prg |
| ADEF1..ADEF4 | C | Sim | Códigos de defeito | manut_eatec.prg |
| AMOTIVO | C | Sim | Motivo | manut_eatec.prg |
| ADOASAC / APROTDOA | C/L / C | Sim | Doação SAC / protocolo doação | manut_eatec.prg |
| ADT_FICHA, ADT_ENV, ADT_RET, ADT_DEV, ADT_ORI, ADT_TQ, ADT_TR, ADTDEST | D | Sim | Datas do ciclo de vida (idem EATEC) | manut_eatec.prg |
| ANF_ENV, ANF_RET, ANF_DEV, ANF_ORI, ANF_TQ, ANF_TR | N | Sim | Notas fiscais do ciclo de vida (idem EATEC) | manut_eatec.prg |
| AHR_DEST | C | Sim | Hora de destinação | manut_eatec.prg |
| AVL_PROD | N(p,2) | Sim | Valor do produto | manut_eatec.prg |
| APOSICAO | C/N | Sim | Posição física | manut_eatec.prg |
| AQUEMPAGA | C | Sim | Responsável pelo custeio | manut_eatec.prg |
| AREMITO / AREM_FL | N / C | Sim | Remito de transporte | manut_eatec.prg |
| AVIA_ETQ | N | Sim | Via de etiqueta | manut_eatec.prg |
| AUSER2 | C | Sim | Usuário de alteração | manut_eatec.prg |

### Relacionamentos
- `EATEC_R->ANUM_FICHA` → `EATEC_LOG.ANUM_FICHA`
- Estrutura espelha `EATEC` (subconjunto de campos); mesma chave de negócio produto+série

### Rotinas .prg relevantes
- `manut_eatec.prg`, `alt_ficha.prg`, `del_ficha.prg`, `dupl_ficha.prg`, `etiqfichaenc.prg` — todos consultam `EATEC_R` como fallback quando a ficha não está em `EATEC`

### Observações / Inferências assumidas
- Não foi localizada rotina de "arquivamento" (mover de EATEC para EATEC_R) no conjunto de arquivos varridos; presume-se rotina batch não capturada pelo grep de alias (possivelmente feita via SQL/Oracle direto, já que o sistema está em migração Oracle — ver comentários "RFS36907 - Migracao Oracle" espalhados por vários arquivos do domínio).

---

## CARQNORMA (CN/BN — Circular/Boletim Normativo)
**Propósito de negócio:** Cadastro, aprovação e controle de divulgação de normativos internos — Circulares Normativas (CN) e Boletins Normativos (BN). **Observação importante:** não existe uma tabela física literalmente chamada `CARQNORMA`; esse é o nome de uma **variável macro** (`cArqNorma`) em `gan_rgp.prg` que aponta dinamicamente para o alias físico `CNORMA` (quando `cTipoNorma="CN"`) ou `BNORMA` (quando `cTipoNorma="BN"`) — ambas as tabelas compartilham exatamente a mesma estrutura de campos, acessada sempre via `&cArqNorma->campo`. Documentado aqui como uma única entidade lógica "CN/BN" por ser esse o alias de código mais próximo do nome solicitado.
**Prefixo de campos:** `c`
**Chave de consulta / índice principal:** Provável `CNUM` (número da norma) + `CTIPO`/ano [INFERÊNCIA — DbSetOrder não localizado explicitamente no trecho varrido; a tabela é sempre acessada por `sele &cArqNorma` seguido de `locate`/navegação sequencial, não por `DbSeek` direto].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CNUM | N | Não | Número da norma (CN/BN) | gan_rgp.prg |
| CTITULO | C | Sim | Título da norma | gan_rgp.prg |
| CTEXTO | C (memo) | Sim | Texto/corpo da norma | gan_rgp.prg |
| COBJ | C | Sim | Objetivo da norma | gan_rgp.prg |
| CAREA | C | Sim | Área responsável (emissora) | gan_rgp.prg |
| CAREACON | C | Sim | Área(s) com conhecimento/ciência | gan_rgp.prg |
| CAREACUM | C | Sim | Área(s) cumulativas/adicionais | gan_rgp.prg |
| CDATA / CHORA | D / C | Sim | Data/hora de criação | gan_rgp.prg |
| CDATAP | D | Sim | Data de aprovação | gan_rgp.prg |
| CDIV / CDIVULGA | C/D | Sim | Controle de divulgação | gan_rgp.prg |
| CUSER | C | Sim | Usuário responsável/criador | gan_rgp.prg |
| CVERSAO | N | Sim | Versão do documento (controla se pode ser editado: `cversao<2`) | gan_rgp.prg |
| CVIG | D | Sim | Data de vigência | gan_rgp.prg |
| CESTAGIO | C(2) | Sim | Estágio do fluxo (ex.: `"EL"` = elaborada, liberada p/ geração de correio) | gan_rgp.prg |
| CDT_ESTAG | D | Sim | Data do estágio atual | gan_rgp.prg |
| CCARGOE / CNOMEE | C | Sim | Cargo/nome de quem elaborou | gan_rgp.prg |
| CCARGOP / CNOMEP | C | Sim | Cargo/nome de quem aprovou | gan_rgp.prg |
| CAP1..CAP7 | C | Sim | Aprovadores 1 a 7 (workflow de aprovação em cascata) | gan_rgp.prg |
| CAT1..CAT7 | C | Sim | Datas/status de aprovação 1 a 7 [INFERÊNCIA — provavelmente contraparte de CAP*] | gan_rgp.prg |
| CDT1..CDT7 | D | Sim | Datas correspondentes a cada nível de aprovação | gan_rgp.prg |
| CAP_EO | C | Sim | Aprovador específico (EO) | gan_rgp.prg |

### Relacionamentos
- `CNORM_PC->MNSIG/MNPROC` — pasta de processos vinculada à norma (usada tanto para CN quanto BN)
- `CNS_EXC->CNUM_CN` → `CN(BN)ORMA.CNUM` — cadastro de exceções por norma
- `GANSENHA->CUSER` — usuário/senha do sistema (controle de permissão de edição)

### Rotinas .prg relevantes
- `gan_rgp.prg` — módulo completo de elaboração, aprovação, divulgação e consulta de CN/BN (rotinas internas `rg_1` a `rg_N` para cada opção de menu)

### Observações / Inferências assumidas
- Como não existe uma tabela `CARQNORMA` literal, este bloco documenta a entidade lógica **CNORMA/BNORMA**, que é o que o nome do domínio provavelmente pretendia referenciar. Caso exista de fato uma tabela `CARQNORMA` física em outro módulo fora da raiz varrida (ex.: subdiretório não incluído nos 1436 arquivos), ela não foi localizada.
- Índices/ordens de busca não foram confirmados via `DbSetOrder` — a tela usa navegação sequencial (`locate for`/browse), então a chave apresentada é inferência baseada no campo `CNUM`.

---

## CTRLARQM
**Propósito de negócio:** Controle de arquivos de integração EDI-Frete com transportadoras — registra o recebimento/processamento de arquivos de ocorrência de transporte (rastreamento/tracking) enviados pelas transportadoras, evitando reprocessamento duplicado.
**Prefixo de campos:** nenhum (nomes descritivos diretos)
**Chave de consulta / índice principal:** Order(1) = não confirmado explicitamente; Order(2) = `DTOS(Data)`; Order(3) = `Chave` (chave de negócio de 26 posições, usada para deduplicação).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | N(1) | Não | Empresa | gan_5d.prg |
| FILIAL | C(2) | Não | Filial (CD) | gan_5d.prg |
| CODTRA | C(7) | Não | Código da transportadora | gan_5d.prg |
| CODARQ | C(5) | Não | Código do tipo de arquivo EDI (ex.: `"00003"`) | gan_5d.prg |
| CHAVE | C(26) | Não | Chave única do registro de ocorrência (dedup) | gan_5d.prg |
| DATA | D | Sim | Data do movimento/ocorrência | gan_5d.prg |
| HORA | C | Sim | Hora do movimento | gan_5d.prg |
| NOMARQ | C | Sim | Nome do arquivo processado | gan_5d.prg |
| TRACKING | C | Sim | Código/status de rastreamento (tracking number) | gan_5d.prg |
| REPROC | L/C | Sim | Flag indicando necessidade de reprocessamento | gan_5d.prg |
| USUARIO | C | Sim | Usuário/processo que gravou o registro | gan_5d.prg |

### Relacionamentos
- `CTRLARQM->FILIAL` → `GANEMP.GFILIAL` — filial/CD
- `CTRLARQM->CODTRA` — transportadora (tabela de transportadoras, fora do escopo)
- Relacionado a notas fiscais de expedição via `FRSAID`/`ERENT` indiretamente (o painel de ocorrências cruza a movimentação de arquivo com notas fiscais expedidas) [INFERÊNCIA]

### Rotinas .prg relevantes
- `gan_5d.prg` (função `F_ContaArqOcorrent`) — processa e contabiliza ocorrências de arquivo EDI-frete por CD/transportadora/tipo de arquivo, filtrando filiais habilitadas no parâmetro `_CD_EDIFRETE`
- `painel_ocorren.prg` — painel de visualização de ocorrências de transporte
- `ganlib4.prg` — funções de apoio de busca por chave

### Observações / Inferências assumidas
- O significado exato de `CODARQ="00003"` (tipo de arquivo) não está documentado; é tratado como valor mágico no código.
- `REPROC` foi inferido como indicador lógico pelo nome; uso exato (leitura/gravação) não foi 100% isolado no grep superficial.

---

## EXTPESQ
**Propósito de negócio:** Cadastro de parâmetros de extrações/pesquisas de marketing e CRM (REC — Relacionamento com Cliente) — define filtros (período, canal de venda, CEP, tipo de pessoa, produto/linha/serviço, exigência de e-mail, considerar venda futura, valor mínimo) usados pelo motor de extração `extdados.prg` para gerar listas de clientes/vendas elegíveis para uma determinada pesquisa/campanha. **Esta é a única tabela do domínio com análise técnica prévia validada em produção**, documentada em `docs-claude/appendix/_consolidado_analises_legadas.md` (linhas ~12800-13761), incluindo bugs confirmados no motor de extração.
**Prefixo de campos:** `f` (filtro) para parâmetros; sem prefixo para campos de controle
**Chave de consulta / índice principal:** Order(1) = `ID_PESQ`. Order(2) = `DT_AGENDA + STATUS` (usado pelo agendador batch para localizar pesquisas pendentes de execução: `WHERE dt_agenda = ? AND status = 'P'`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ID_PESQ | N | Não | Identificador único da pesquisa (chave order 1) | agendaext.prg, extdados.prg |
| PESQUISA | C | Sim | Nome/descrição da pesquisa | agendaext.prg |
| STATUS | C(1) | Sim | Status da pesquisa (`"P"` = pendente de execução) | extdados.prg |
| ACAO | C | Sim | Ação a executar | agendaext.prg |
| CAMPO / CHAVE / DETALHE | C | Sim | Metadados genéricos (usados em conjunto com DETEXTPESQ) | agendaext.prg |
| DT_SOLIC / HR_SOLIC | D / C | Sim | Data/hora da solicitação | agendaext.prg |
| DT_AGENDA | D | Não (para exec.) | Data agendada para execução (chave order 2) | extdados.prg |
| DT_EXEC / HR_EXEC | D / C | Sim | Data/hora efetiva de execução | agendaext.prg |
| USER_SOLIC | C | Sim | Usuário solicitante | agendaext.prg |
| EMAIL_RESP | C | Sim | E-mail do responsável | agendaext.prg |
| DTINICIO / DTFIM | D | Sim | Período de vigência da pesquisa em si | agendaext.prg |
| FDTINIPER / FDTFIMPER | D | Sim | **Filtro:** período de vendas a considerar (`vmbase->bdt` deve estar neste intervalo) | extdados.prg |
| FCANALVDA | C | Sim | **Filtro:** canais de venda selecionados (string de códigos; comparado via `at(cCanalVenda,...)`) | extdados.prg |
| FCEPINI / FCEPFIM | C | Sim | **Filtro:** faixa de CEP do cliente | extdados.prg |
| FESTADO | C | Sim | **Filtro:** UF(s) excluída(s)/incluída(s) | extdados.prg |
| FCIDADE | C/N | Sim | **Filtro:** cidade(s) excluída(s)/incluída(s) | extdados.prg |
| FTIPOPESS | C(1) | Sim | **Filtro:** tipo de pessoa (F/J), `"A"` = ambos | extdados.prg |
| FTIPOPROD | C | Sim | **Filtro:** tipo de produto excluído | extdados.prg |
| FLINHA | C | Sim | **Filtro:** linha de produto excluída | extdados.prg |
| FPRODUTO | C | Sim | **Filtro:** produto específico excluído | extdados.prg |
| FSERVICO / FTIPOSERV | C | Sim | **Filtro:** serviços/tipo de serviço (tipos E/F — expedição) | extdados.prg |
| FCADEMAIL | C(1) | Sim | **Filtro:** `"S"` = listar somente cadastros com e-mail | extdados.prg |
| FVF | C(1) | Sim | **Filtro:** `"S"/"N"` considerar venda futura (VF/MF) — **ignorado nos tipos E/F, bug confirmado** | extdados.prg |
| FVALOR / FVALORMIN | N(p,2) | Sim | **Filtro:** valor mínimo acumulado por cliente pós-consolidação | extdados.prg |
| FPESQANT | C | Sim | **Filtro:** regra de "pesquisas anteriores" (listar/não listar quem já recebeu outra pesquisa) — **lógica invertida quando ação="S", bug confirmado** | extdados.prg |
| FTIPOPESQ | C | Sim | Tipo de pesquisa | agendaext.prg |
| FORIGEMLC | C | Sim | Origem (loja/canal) | agendaext.prg |
| FLISTARLC | C | Sim | Filtro de listagem por loja/canal | agendaext.prg |
| FINIAGENDA / FFIMAGENDA | D | Sim | Janela de agendamento | agendaext.prg |
| FINIFECLC / FFIMFECLC | D | Sim | Janela de fechamento loja/canal | agendaext.prg |
| FDTINICRM / FDTFIMCRM | D | Sim | Período específico para integração CRM | agendaext.prg |
| SR_RECNO | N | Não | Recno técnico (Oracle) | extdados.prg |

### Relacionamentos
- `EXTPESQ->ID_PESQ` → `DETEXTPESQ.ID_PESQ` (tabela de detalhe, fora do escopo deste documento, contém `CAMPO`/`CHAVE` por pesquisa — usada para a regra "pesquisas anteriores")
- Consome dados de `VMBASE` (vendas base local), `FRSAID` (saída/expedição), `SCADGER`/`SCADGERC` (cadastro de cliente e complementar), `SCADCID` (cidade), `MAT`/`ECADMAT` (produto) durante a extração

### Rotinas .prg relevantes
- `agendaext.prg` — tela de cadastro/agendamento de pesquisas de extração
- `extdados.prg` — motor batch que lê `EXTPESQ`, aplica todos os filtros e gera a extração final (arquivo de saída +, em versão evoluída, log de descarte por registro via função `GravaDescarte`)

### Observações / Inferências assumidas
- **Fonte primária (validada em produção)** — ver `_consolidado_analises_legadas.md`. Falhas confirmadas no motor:
  1. Vendas com tabela `F7_FL_` (automação) recebem canal interno `"U"`, que nunca é selecionável na tela → descartadas silenciosamente em toda extração.
  2. Filtro "Pesquisas Anteriores" com ação `"S"` tem lógica invertida (descarta ao invés de incluir).
  3. `FVF` é ignorado nos tipos E/F (expedição) — notas VF/MF são incluídas incondicionalmente nesses tipos.
  4. Ao gravar `DTENTREGA`, o alias `FRSAID` pode estar posicionado em registro residual se o seek anterior falhar, gravando data de entrega de outra NF.

---

## FCORREIO
**Propósito de negócio:** Controle de objetos postais dos Correios (SEDEX/PAC) — pré-cadastro de faixas/códigos de objeto disponíveis por filial, posterior vínculo com romaneio/nota fiscal de expedição e validade do objeto (rastreamento de encomendas enviadas por Correios como alternativa/complemento à transportadora).
**Prefixo de campos:** `s`
**Chave de consulta / índice principal:** Order(1) = `SNUMREG` (número sequencial de carga, `Str(nCont,8)`). Order(2) = usado para localizar "próximo objeto disponível" (`DbSeek("        0")`). Order(6) = `SFIL+DTOS(SDATA)` [uso identificado em `gan_23f.prg`].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| SNUMREG | N(8) | Não | Número sequencial de registro/carga do lote de objetos (chave order 1) | gan_1.prg |
| STIPO | C | Sim | Tipo de objeto/carga (SEDEX/PAC etc.) | gan_1.prg |
| SOBJCORR | C | Sim | Código do objeto postal (código de rastreamento dos Correios) | gan_1.prg |
| VALIDADE | D | Sim | Data de validade do objeto postal | gan_1.prg |
| SORDER | C | Sim | Campo de ordem/valor de controle (reaproveitado; nome pouco claro no código) [INFERÊNCIA] | gan_1.prg |
| SFILOBJ | C(2) | Não | Filial proprietária do objeto (permite mesmo objeto em filiais diferentes) | gan_1.prg |
| SEMP / SFIL | N(1) / C(2) | Sim | Empresa/filial do documento vinculado (após uso) | gan_23f.prg |
| SNUMDOC | N | Sim | Número do documento (NF/pedido) vinculado ao objeto quando utilizado | gan_1.prg |
| SSERIE | C | Sim | Série do documento vinculado | gan_23f.prg |
| SDATA | D | Sim | Data de vínculo/expedição | gan_23f.prg |
| SROMANEIO | N/C | Sim | Número do romaneio de expedição vinculado | ganlib3.prg |
| SPESO | N(p,3) | Sim | Peso do objeto/pacote | ganlib3.prg |

### Relacionamentos
- `FCORREIO->SNUMDOC+SSERIE+SFIL` → `FRSAID` (nota fiscal de saída/expedição) — objeto postal vinculado à NF expedida [INFERÊNCIA baseada no padrão de campos]
- `FCORREIO->SFILOBJ` → `GANEMP.GFILIAL`

### Rotinas .prg relevantes
- `gan_1.prg` — carga/cadastro de faixas de objetos e vínculo com expedição
- `gan_23f.prg` — vínculo do objeto postal ao romaneio/NF de expedição (bloco de "Ajustes Romaneio")
- `internet.prg`, `libintegra.prg`, `send_status_web.prg`, `send_status_web_pend.prg` — integração de status de rastreamento com portal/site
- `ss_gan_ctrlx.prg` — controle/relatório de objetos Correios

### Observações / Inferências assumidas
- O campo `SORDER` tem nome ambíguo no código-fonte original (reutilizado para armazenar uma variável chamada `cValidade`, apesar do nome sugerir "ordem"); mantido conforme observado, marcado como inferência de propósito.

---

## LOG_CLI
**Propósito de negócio:** Log de auditoria genérico de alterações no cadastro de clientes (`SCADGER`) — grava o valor "de" e "para" de cada campo alterado, por qual módulo/rotina (`LTAB`) e usuário, com pilha de chamada para rastreabilidade.
**Prefixo de campos:** `l`
**Chave de consulta / índice principal:** Não há evidência de `DbSetOrder`/`DbSeek` — a tabela é usada apenas para `DbAppend`/gravação (log write-only, consultado depois por relatório/tela genérica) [INFERÊNCIA].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LCOD | N/C | Não | Código do cliente alterado (RCOD de SCADGER) | api-customer.prg, ganlib4.prg |
| LCAMPO | C | Não | Nome do campo alterado (ex.: `"RBLOQ"`, `"STATUS"`, `"RNOM"`, `"RTEL"`) | api-customer.prg |
| LDE | C | Sim | Valor anterior do campo | api-customer.prg |
| LPARA | C | Sim | Novo valor do campo | api-customer.prg |
| LUSER | C | Sim | Usuário responsável pela alteração | api-customer.prg |
| LDATA | D | Sim | Data da alteração | api-customer.prg |
| LHORA | C | Sim | Hora da alteração | api-customer.prg |
| LTAB | C | Sim | Origem/módulo da alteração (ex.: `"LC"` = lista de casamento) | monitorlc.prg |
| LCALLSTACK | C (memo) | Sim | Pilha de chamada da rotina que originou a alteração (`CallStackTxt()`/`WhereAmI()`) | api-customer.prg |

### Relacionamentos
- `LOG_CLI->LCOD` → `SCADGER.RCOD` — cliente alterado

### Rotinas .prg relevantes
- `api-customer.prg` — API de atualização de cliente (bloqueio/desbloqueio, status) grava log a cada campo alterado
- `ganlib4.prg` — alteração de status de cliente com log e justificativa
- `monitorlc.prg` — monitor de Lista de Casamento (RFS13508) grava alterações de nome/telefone do cliente
- `ss_gan_tela_cliente_fiscal.prg` — tela fiscal de cliente, também grava neste log

### Observações / Inferências assumidas
- Nenhum índice explícito localizado; presumível que consultas usem filtro sequencial por `LCOD`+`LDATA` em telas de relatório não capturadas no grep de `DbSetOrder`.

---

## FOPECEL
**Propósito de negócio:** Cadastro de operadoras de telefonia celular (parametrização comercial) — define, por operadora, as condições de comissionamento (pré-pago/pós-pago), margens, forma de pagamento e dados administrativos usados na venda de planos/aparelhos de celular.
**Prefixo de campos:** `f`
**Chave de consulta / índice principal:** Order(1) = `FOPER` (código da operadora) — `FOPECEL->(DbSetOrder(1), DbSeek(cOperadora))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FOPER | C | Não | Código da operadora (chave) | lib_m1.prg, imp_celular.prg |
| FATIVO | L/C | Sim | Indicador de operadora ativa | ganlib2.prg |
| FCODOPER | C | Sim | Código complementar/externo da operadora | ganlib2.prg |
| FCOMISPOS | N(p,2) | Sim | Comissão pós-pago | ganlib2.prg |
| FCOMISPRE | N(p,2) | Sim | Comissão pré-pago | ganlib2.prg |
| FMRGPOS | N(p,2) | Sim | Margem pós-pago | ganlib2.prg |
| FMRGPRE | N(p,2) | Sim | Margem pré-pago | ganlib2.prg |
| FTECELPOS | N(p,2) | Sim | Taxa/tarifa celular pós-pago | ganlib2.prg |
| FTECELPRE | N(p,2) | Sim | Taxa/tarifa celular pré-pago | ganlib2.prg |
| FVPCPOS | N(p,2) | Sim | Valor de ponto de comissão pós-pago [INFERÊNCIA] | ganlib2.prg |
| FVPCPRE | N(p,2) | Sim | Valor de ponto de comissão pré-pago [INFERÊNCIA] | ganlib2.prg |
| FTRCPRCPRE | N(p,2) | Sim | Valor de troca/preço pré-pago [INFERÊNCIA] | ganlib2.prg |
| FADMFIX | N(p,2) | Sim | Taxa administrativa fixa | ganlib2.prg |
| FCXNF | C | Sim | Caixa/NF de referência | caixa_lib.prg |
| FDIRPGT | C | Sim | Direcionador de pagamento | ganlib2.prg |
| FDIRPGTTST | C | Sim | Direcionador de pagamento (teste) | ganlib2.prg |
| FFORPGT | C | Sim | Forma de pagamento | ganlib2.prg |
| FCOMISPOS/PRE (repetido acima) | | | | |

### Relacionamentos
- `FOPECEL->FOPER` — referenciado por cadastros de planos de celular (`FCARP_CEL`, fora do escopo) e por `IMP_CELULAR.PRG` na validação de arquivo de importação de vendas de celular

### Rotinas .prg relevantes
- `imp_celular.prg` — importação/validação de arquivo de vendas de celular (valida operadora contra FOPECEL)
- `lib_m1.prg` — cálculo de comissão de venda de celular por operadora
- `caixa_lib.prg` / `caixa_lib_old.prg` — PDV, consulta condições da operadora no fechamento de venda
- `ganlib2.prg` — cadastro/manutenção de FOPECEL

### Observações / Inferências assumidas
- Vários campos de comissão/margem têm nomes truncados/abreviados (`FVPCPOS`, `FTRCPRCPRE`) cujo significado exato não pôde ser confirmado por comentário no código; inferido pelo padrão de nomenclatura financeira do módulo.

---

## PDEVCOMP
**Propósito de negócio:** Cabeçalho de **Pedido de Devolução de Compra** (PDC) — documento de devolução de mercadoria ao fornecedor, com dados fiscais (ICMS, ICMS-ST, IPI, PIS/COFINS), frete, condição de pagamento e vínculo opcional com ficha técnica de assistência técnica (EATEC).
**Prefixo de campos:** `s`
**Chave de consulta / índice principal:** Order(1) = `SEMP+SFIL+SNUMDOC` (`cPed_dev_comp`) — `PDEVCOMP->(DbSetOrder(1), DbSeek(cPed_dev_comp))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| SEMP | N(1) | Não | Empresa | ajusta_nfe_tz.prg |
| SFIL | C(2) | Não | Filial | ajusta_nfe_tz.prg |
| SNUMDOC | N(6) | Não | Número do pedido de devolução (chave) | ajusta_nfe_tz.prg, imprime_pdc.prg |
| SCHAVEDOC | C | Sim | Chave do documento (composta) | emiss_nfcompl.prg |
| SCLI | C | Sim | Código do cliente/fornecedor de origem (contexto de devolução) | ajusta_nfe_tz.prg |
| SCID | N | Sim | Código da cidade | ajusta_nfe_tz.prg |
| SVEND | C | Sim | Código do vendedor | ajusta_nfe_tz.prg |
| SDTDOC / SHRDOC | D / C | Sim | Data/hora do documento | pdevcomp fields |
| SDTSAI | D | Sim | Data de saída | pdevcomp fields |
| SDTEE | D | Sim | Data de entrada em estoque [INFERÊNCIA] | pdevcomp fields |
| SSERIE / SSERIE_NFE | C | Sim | Série do documento / série da NF-e | pdevcomp fields |
| SFINNFE | C | Sim | Finalidade da NF-e | pdevcomp fields |
| STIPDOC | C | Sim | Tipo de documento | pdevcomp fields |
| STIPFRETE | C | Sim | Tipo de frete (CIF/FOB) | pdevcomp fields |
| STRANS | C | Sim | Transportadora | pdevcomp fields |
| SNOP | C | Sim | Natureza da operação | pdevcomp fields |
| SICM / SIPI / SPIS / SCONFINS | N(p,2) | Sim | Valores de ICMS/IPI/PIS/COFINS do documento | pdevcomp fields |
| SBCICM | N(p,2) | Sim | Base de cálculo do ICMS | pdevcomp fields |
| SSTICM / SSTBCICM / SSTGUIA | N(p,2)/N(p,2)/C | Sim | ICMS-ST, base de cálculo ST, guia de recolhimento ST | pdevcomp fields |
| SSUBICM / SSUBCOD | N/C | Sim | ICMS substituto / código de substituição | pdevcomp fields |
| SMERC | N(p,2) | Sim | Valor da mercadoria | pdevcomp fields |
| SFRET | N(p,2) | Sim | Valor do frete | pdevcomp fields |
| SDESPSRV | N(p,2) | Sim | Despesas de serviço | pdevcomp fields |
| SPED | C/N | Sim | Referência ao pedido de compra original | pdevcomp fields |
| SCPGTO / SCPTX / SCPFREE | C/N | Sim | Condição de pagamento / taxa / condição livre | pdevcomp fields |
| SCOMIS_C / PCOMISRET | N(p,2) | Sim | Comissão / percentual de comissão de retorno | pdevcomp fields |
| SENC_CP | N(p,2) | Sim | Encargo de compra | pdevcomp fields |
| SHIST | C | Sim | Histórico/observação | pdevcomp fields |
| SPRT | C | Sim | Porta/protocolo [INFERÊNCIA] | pdevcomp fields |
| SSEQ | N | Sim | Sequência (usado com SCLI para localizar filial via SCADGERE) | ajusta_nfe_tz.prg |
| SFICHATEC | N(10) | Sim | Ficha técnica de assistência técnica vinculada (FK para EATEC) | pdevcomp fields |
| STAB / STABF / STABORIG | C | Sim | Tabela de preço / tabela fiscal / tabela de origem | pdevcomp fields |
| SUSER | C | Sim | Usuário responsável | pdevcomp fields |
| IPIDEVOL | N(p,2) | Sim | IPI de devolução | pdevcomp fields |

### Relacionamentos
- `PDEVCOMP->SEMP+SFIL+SNUMDOC+SSERIE` → `PDEVCOMPITENS` (itens do pedido de devolução) — 1:N
- `PDEVCOMP->SFICHATEC` → `EATEC.ANUM_FICHA` — vínculo com ficha técnica (devolução originada de assistência técnica)
- `PDEVCOMP->SEMP+SFIL` → `GANEMP` — empresa/filial
- `PDEVCOMP->SCLI+SSEQ` → `SCADGERE` — endereço/filial do cliente/fornecedor

### Rotinas .prg relevantes
- `emiss_nfcompl.prg` / `emiss_nfcompl_new.prg` — emissão da NF-e complementar de devolução de compra
- `imprime_pdc.prg` — impressão do "Pedido de Devolução de Compra"
- `ajusta_nfe_tz.prg` — ajuste de timezone/dados fiscais do PDC
- `res_tecn.prg` — resultado técnico (vínculo com assistência técnica)
- `gan_1.prg`, `gan_2.prg` — módulos de estoque que originam a devolução

### Observações / Inferências assumidas
- O nome "PDC" (Pedido de Devolução de Compra) foi confirmado pelo texto literal impresso em `imprime_pdc.prg` (`"P E D I D O   D E   D E V O L U C A O"` + `"D E   C O M P R A"`).

---

## PDEVCOMPITENS
**Propósito de negócio:** Itens (linhas) do Pedido de Devolução de Compra — detalhamento fiscal por produto: ICMS, ICMS-ST, IPI, PIS/COFINS, custo de reposição, bônus/frete rateado.
**Prefixo de campos:** `r`/`rs`
**Chave de consulta / índice principal:** Order(1) = `SEMP+SFIL+SNUMDOC(6)+SSERIE` (chave do cabeçalho) `+ código do item` — `pdevcompitens->(DbSetOrder(1), DbSeek(cChaveDoctoEst+avCodOrig[ii]))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RSEMP / RSFIL | N(1) / C(2) | Não | Empresa/Filial (cabeçalho) | ajusta_nfe_tz.prg, emiss_nfcompl.prg |
| RSDOC | N | Não | Número do documento (cabeçalho) | pdevcompitens fields |
| RSSERIE | C | Sim | Série do documento | pdevcompitens fields |
| RSCOD / RSCODAUX / RSCODORIG | C | Não/Sim | Código do produto / código auxiliar / código de origem | pdevcompitens fields |
| RSQTE | N(p,3) | Sim | Quantidade | pdevcompitens fields |
| RSUNIT | N(p,4) | Sim | Valor unitário | pdevcompitens fields |
| RCUST / RCUSTF / RCUST_AVP | N(p,2) | Sim | Custo / custo final / custo médio ponderado | pdevcompitens fields |
| RSMEDMOVEL | N(p,2) | Sim | Custo médio móvel | pdevcompitens fields |
| RALIQICM / RALIQIPI | N(p,2) | Sim | Alíquota ICMS/IPI | pdevcompitens fields |
| RSBC_COF / RSBC_IPI / RSBC_PIS / RSBCICMSF | N(p,2) | Sim | Bases de cálculo COFINS/IPI/PIS/ICMS | pdevcompitens fields |
| RSVR_COF / RSVR_IPI / RSVR_PIS / RSVR_ICMS / RSVR_ICMSF | N(p,2) | Sim | Valores de COFINS/IPI/PIS/ICMS/ICMS-Fronteira | pdevcompitens fields |
| RSCST_COF / RSCST_IPI / RSCST_PIS | C | Sim | CST de COFINS/IPI/PIS | pdevcompitens fields |
| RSCONFINS / RSPIS | N(p,2) | Sim | Valores adicionais de COFINS/PIS | pdevcompitens fields |
| RPISCOSAI | C/N | Sim | Situação PIS/COFINS na saída (relaciona-se a PISCOENT) | pdevcompitens fields |
| RSC_ICMST / RSMARG_ST | N(p,2) | Sim | ICMS-ST calculado / margem ST | pdevcompitens fields |
| RSTBCICM / RSTALIQICM | N(p,2) | Sim | Base/alíquota de ICMS-ST | pdevcompitens fields |
| BCICMSTENT / VRICMSTENT | N(p,2) | Sim | Base/valor de ICMS-ST na entrada | pdevcompitens fields |
| RSRED_BC | N(p,2) | Sim | Redução de base de cálculo | pdevcompitens fields |
| RSUBICM | N/C | Sim | ICMS substituto | pdevcompitens fields |
| RSBOX / RSRUA | C | Sim | Posição física (box/rua) do item devolvido | pdevcompitens fields |
| RSVRBONUS | N(p,2) | Sim | Valor de bônus rateado | pdevcompitens fields |
| RSVRFRETE | N(p,2) | Sim | Valor de frete rateado | pdevcompitens fields |
| RSENC_UNIT | N(p,2) | Sim | Encargo unitário | pdevcompitens fields |
| RSDESPSRV | N(p,2) | Sim | Despesa de serviço do item | pdevcompitens fields |
| RSNOP | C | Sim | Natureza da operação do item | pdevcompitens fields |
| RSPED | C/N | Sim | Pedido de compra de origem | pdevcompitens fields |
| RSSTGUIA | C | Sim | Guia de recolhimento ST | pdevcompitens fields |
| RSTABF | C | Sim | Tabela fiscal | pdevcompitens fields |
| RDNF_FOR | N/D | Sim | Data/documento da NF do fornecedor de origem | pdevcompitens fields |
| RMERC_OR | C | Sim | Mercadoria de origem [INFERÊNCIA] | pdevcompitens fields |
| RP_ADD / RP_GL / RP_GP / RP_OP | N(p,2) | Sim | Percentuais diversos (adicional, GL, GP, OP) [INFERÊNCIA] | pdevcompitens fields |
| RTRIB / RCODTRIB | C | Sim | Tributação / código de tributação | pdevcompitens fields |
| RV_RF | N(p,2) | Sim | Valor RF (retenção fiscal?) [INFERÊNCIA] | pdevcompitens fields |
| CHAVE_REF / NITEM_REF | C / N | Sim | Chave e número do item de referência (NF original) | pdevcompitens fields |
| SR_RECNO | N | Não | Recno técnico (Oracle) | ajusta_nfe_tz.prg |

### Relacionamentos
- `PDEVCOMPITENS->(RSEMP+RSFIL+RSDOC+RSSERIE)` → `PDEVCOMP.(SEMP+SFIL+SNUMDOC+SSERIE)` — item pertence ao cabeçalho
- `PDEVCOMPITENS->RSCOD` → `MAT`/`STRU` (produto/estrutura) — `stru->(DbSetOrder(2), DbSeek(PadR(rscod,14)))`
- `PDEVCOMPITENS->RPISCOSAI` → conceito compartilhado com `PISCOENT` (regras de PIS/COFINS)

### Rotinas .prg relevantes
- `emiss_nfcompl.prg` / `emiss_nfcompl_new.prg` — geração dos itens da NF-e complementar
- `imprime_pdc.prg` — impressão dos itens do PDC
- `ajusta_nfe_tz.prg` — ajuste/correção de dados fiscais dos itens
- `gan_1.prg`, `gan_2.prg`, `ganlib1.prg` — módulos de estoque/fiscal que alimentam os itens

### Observações / Inferências assumidas
- Vários campos fiscais têm nomes muito abreviados (`RP_ADD`, `RP_GL`, `RP_GP`, `RP_OP`, `RV_RF`) sem comentário explicativo no código; a inferência de propósito é baseada apenas no padrão de nomenclatura fiscal do restante da tabela (percentuais/valores ligados a apuração de ICMS-ST/substituição tributária).

---

## EDADOSINP
**Propósito de negócio:** Dados de campanhas/mensagens de marketing enviadas a clientes vinculadas a certificados de garantia/serviço (`GCERT` de `FRSERV`) — registra envio de comunicação (SMS/e-mail) sobre plano, compra, cancelamento associados a uma campanha.
**Prefixo de campos:** `m`
**Chave de consulta / índice principal:** Order(1) = certificado (`Frserv->gcert`) — `edadosinp->(DbSetOrder(1), DbSeek(Frserv->gcert))`. Order(3) = data (`DtoS(EDATA_INI)`). Order(7) = ano (`Str(nAno,4)`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| MCODS | C | Não | Código do certificado/serviço (chave order 1, relacionado a FRSERV->GCERT) | caixa_lib.prg |
| MCODCLI | C/N | Sim | Código do cliente | caixa_lib.prg |
| MCOD_CAMP | C | Sim | Código da campanha | caixa_lib.prg |
| MARQUIVO | C | Sim | Nome/identificação do arquivo de envio | caixa_lib.prg |
| MPLANO | C | Sim | Código do plano/produto associado | caixa_lib.prg |
| MMARCA / MMODELO | C | Sim | Marca/modelo do produto | caixa_lib.prg |
| MNF | N/C | Sim | Número da nota fiscal de compra | caixa_lib.prg |
| MNSU | C | Sim | NSU (Número Sequencial Único) da transação | caixa_lib.prg |
| MSTATUS | C | Sim | Status do envio/processamento | caixa_lib.prg |
| MDTCOMPRA | D | Sim | Data da compra | caixa_lib.prg |
| MDTENVIO / MHRENVIO | D / C | Sim | Data/hora do envio da comunicação | caixa_lib.prg |
| MDTCANC | D | Sim | Data de cancelamento | caixa_lib.prg |
| MINICIO / MTERMINO | D | Sim | Início/término de vigência | gan_23f.prg |

### Relacionamentos
- `EDADOSINP->MCODS` → `FRSERV.GCERT` — certificado de serviço/garantia
- `EDADOSINP->ESERVCORT` — relacionado a `ESERVCORT.EDATA_INI` (order 3) [tabela fora do escopo]

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — PDV grava dados de campanha no momento da venda de serviço/certificado
- `gan_23f.prg` — processamento/relatório de campanhas
- `interpartner.prg` — integração com parceiro externo de comunicação

### Observações / Inferências assumidas
- Significado exato de "ED" no nome não confirmado por comentário — presumido como abreviação de um módulo de "Envio de Dados"/campanha [INFERÊNCIA].

---

## EFABRIC
**Propósito de negócio:** Cadastro simples de fabricantes de produtos — código de 2 posições (prefixo usado como parte do código de produto `MFAB`) e nome do fabricante, usado em relatórios e integrações (EDI, garantia, seguro).
**Prefixo de campos:** `f`
**Chave de consulta / índice principal:** Order(1) = `FCOD` (código do fabricante, 2 posições) — `efabric->(DbSetOrder(1), DbSeek(left(cProduto,2)))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FCOD | C(2) | Não | Código do fabricante (chave; primeiros 2 caracteres do código de produto) | edi.prg, cpmail.prg |
| FNOM | C | Sim | Nome do fabricante | edi.prg |
| FBLOQ | L/C | Sim | Indicador de fabricante bloqueado | gan_1.prg |
| FUSER | C | Sim | Usuário responsável pelo cadastro | ganlib1.prg |

### Relacionamentos
- `EFABRIC->FCOD` → `MAT.MFAB` — primeiros 2 caracteres do código do produto identificam o fabricante
- Consumido por `EDI.PRG`/`EDI_MAN.PRG`/`EDIIMP.PRG` (integração EDI de estoque com fabricantes), `GERASEGURORSA.PRG`/`GERAGARANTIAMAPFRE.PRG`/`VERIF_MAPFRE.PRG`/`VERIF_ASSURANT*.PRG` (seguros/garantia estendida)

### Rotinas .prg relevantes
- `edi.prg` / `edi_man.prg` / `ediimp.prg` — integração EDI (exporta nome do fabricante nas linhas do arquivo)
- `gan_1.prg`, `gan_5d.prg`, `gan_89.prg` — módulos de estoque/preço que resolvem fabricante a partir do código do produto
- `verif_mapfre.prg`, `verif_assurant.prg`, `verif_assurant_dia.prg` — validação de apólices de seguro por fabricante
- `geragarantiamapfre.prg`, `gerasegurorsa.prg` — geração de arquivos de garantia estendida/seguro

### Observações / Inferências assumidas
- Tabela pequena e simples (apenas 4 campos identificados), mas com altíssima reutilização (30 arquivos) por ser um lookup transversal (código→nome de fabricante) usado em quase todos os módulos que lidam com produtos, garantia e seguro.

---

## EXTRACAO
**Propósito de negócio:** **[TABELA TEMPORÁRIA]** — não é uma tabela física única; é um **nome de alias reutilizado** por pelo menos 5 rotinas de extração/relatório distintas e não relacionadas, cada uma criando sua própria estrutura via `DbCreate(..., "EXTRACAO")` como arquivo de trabalho local (staging), tipicamente para gerar CSV/planilha de conciliação ou envio a sistemas externos (SAP).
**Prefixo de campos:** variável por rotina (`s_`/`e_` em `rel_consiste_zfungan.prg`; sem prefixo nas demais)
**Chave de consulta / índice principal:** Variável por rotina. Em `rel_consiste_zfungan.prg`: `INDEX ON S_DOC_FAT` + busca por `DbSeek(fr_sap_tmp->DOC_FAT)`.

### Campos (união de todas as instâncias observadas — **não coexistem na mesma estrutura**)
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| **Instância 1 — `rel_consiste_zfungan.prg` (conciliação GAN×SAP, notas tipo "TM")** | | | | |
| S_TIPO_GAN | C(2) | Sim | Tipo de nota no GAN (saída) | rel_consiste_zfungan.prg |
| S_TIPO_SAP | C(2) | Sim | Tipo de nota no SAP (saída) | rel_consiste_zfungan.prg |
| S_DOC_FAT | C(10) | Não | Documento de faturamento SAP (chave índice) | rel_consiste_zfungan.prg |
| S_FILIAL | C(2) | Sim | Filial de saída | rel_consiste_zfungan.prg |
| S_NOTA_EXT / S_SERIE / S_DATA | N(6)/C(2)/D | Sim | NF externa, série, data (saída) | rel_consiste_zfungan.prg |
| E_TIPO / E_DOC_FAT / E_FILIAL | C(2)/C(10)/C(2) | Sim | Tipo, documento, filial (entrada) | rel_consiste_zfungan.prg |
| E_NOTA_EXT / E_NOTA_INT / E_SERIE / E_DATA | N(9)/N(9)/C(2)/D | Sim | NF externa/interna, série, data (entrada) | rel_consiste_zfungan.prg |
| OBS | C(25) | Sim | Observação de inconsistência | rel_consiste_zfungan.prg |
| **Instância 2 — `ss_gan_ext_credfi.prg` (extração de crédito fiscal)** | | | | |
| COD_FIL | C(2) | Sim | Filial | ss_gan_ext_credfi.prg |
| (demais campos específicos — ver rotina) | — | — | Estrutura própria de crédito fiscal | ss_gan_ext_credfi.prg |
| **Instância 3 — `ss_gan_ext_pedant.prg` (pedidos pendentes)** | | | | |
| FILIAL, PEDIDO, DATA, FORNECEDOR/CLIENTE | C/N/D | Sim | Extração de pedidos antigos/pendentes | ss_gan_ext_pedant.prg |
| **Instância 4 — `ss_gan_extprodicmst.prg` (produtos ICMS-ST)** | | | | |
| PRODUTO, NCM, CFOP, ALIQICMS, MVA, BC, RED_BC | C/N | Sim | Extração de produtos para apuração de ICMS-ST | ss_gan_extprodicmst.prg |
| **Instância 5 — `ss_gan_extvendint.prg` (vendas internas)** | | | | |
| FILIAL, CLIENTE, PEDIDO, VALOR, DATA | C/N/D | Sim | Extração de vendas entre filiais (internas) | ss_gan_extvendint.prg |
| **Campos observados de forma agregada (union grep, não atribuíveis a uma única instância)** | | | | |
| ALI_IPI, APROVADOR, CFOP, CIDADE, CLIENTE, COD_CLI, COD_FOR, DATA_CAD, DESCRICAO, EMBALAGEM, ICMS, MVA, NCM, NOM_CLI, NOME, NRO_DEV, ORIGEM, PORTARIA, PRODUTO, QTD_EMBALA, QTD_MEDIDA, RAZ_SOC, SER_DEV, STATUS_FOR, TABELA, TIPO_FOR, UF, UF_FOR, UFDES, UFORI, ULT_ALTERA, UNI_MEDIDA, USUARIO, VAL_DEV, VALOR | C/N/D (variável) | Sim | Campos diversos de relatórios de extração ad-hoc (cadastro de fornecedores/produtos/devoluções) | ss_gan_ext_*.prg |

### Relacionamentos
- Instância 1: `EXTRACAO->S_DOC_FAT` ↔ `FR_SAP_TMP.DOC_FAT` (tabela temporária SAP); compara com `ERENT`/`FRSAID` (entrada/saída GAN)
- Demais instâncias: relacionamentos específicos a cada relatório `SS_GAN_EXT_*` (fornecedores, produtos, pedidos) — não detalhados por serem estruturas ad-hoc descartáveis

### Rotinas .prg relevantes
- `rel_consiste_zfungan.prg` — relatório de consistência entre notas GAN e documentos SAP (tipo "TM")
- `ss_gan_ext_credfi.prg` — extração de crédito fiscal
- `ss_gan_ext_pedant.prg` — extração de pedidos antigos/pendentes
- `ss_gan_extprodicmst.prg` — extração de produtos para ICMS-ST
- `ss_gan_extvendint.prg` — extração de vendas internas entre filiais

### Observações / Inferências assumidas
- **Confirmado como tabela temporária local** em todas as instâncias via `DbCreate(...)` + `Use (arquivo) Alias extracao New Exclusive`. Não existe uma tabela persistente `EXTRACAO` no banco Oracle; o nome é reaproveitado por convenção entre programadores para "arquivo de trabalho de extração".
- Este documento não expande cada instância campo-a-campo com tipos exatos por não fazer parte do escopo de integrações externas propriamente dito (são relatórios internos que usam o nome "extração" de forma genérica); apenas a instância 1 (mais rica, conciliação SAP) foi detalhada por completo a partir do `aStruc` do `DbCreate`.

---

## ETERCMOV
**Propósito de negócio:** Movimento de estoque de mercadoria de **terceiros** (consignação) — registra entradas (`E`) e saídas (`S`) de produtos pertencentes a terceiros armazenados/movimentados pela empresa, com custo e valor, usado para reconciliar o saldo de terceiros (`ECADMOV`).
**Prefixo de campos:** `v`
**Chave de consulta / índice principal:** Order(2) confirmado em uso (`etercmov->(DbSetOrder(2))`); chave provável `VCOD+VFIL` (produto+filial) [INFERÊNCIA — composição exata da chave order 2 não isolada via grep simples].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| VEMP / VFIL | N(1) / C(2) | Não | Empresa/Filial | gan_89.prg |
| VCOD | C | Não | Código do produto | canc_dev.prg, gan_89.prg |
| VES | C(1) | Não | Entrada/Saída (`"E"`/`"S"`) | canc_dev.prg, conf_terc.prg |
| VQTE | N(p,3) | Sim | Quantidade movimentada | canc_dev.prg |
| VVAL | N(p,2) | Sim | Valor movimentado | canc_dev.prg |
| VCUST | N(p,2) | Sim | Custo do item | etercmov fields |
| VDOCNUM | N | Sim | Número do documento (NF) de origem | gan_89.prg |
| VDOCDT | D | Sim | Data do documento | gan_89.prg |
| VDOCTIP | C | Sim | Tipo de documento | etercmov fields |
| VFOR | C | Sim | Código do terceiro/fornecedor consignante | etercmov fields |
| VSERIE | C | Sim | Série do documento | etercmov fields |
| VTIP | C | Sim | Tipo de movimento | etercmov fields |
| VUSER | C | Sim | Usuário responsável | etercmov fields |

### Relacionamentos
- `ETERCMOV->VCOD+VFIL` → `ECADMOV.TFTER+...` — saldo consolidado de mercadoria de terceiros (`seek str(nfir,1)+ffir+ecadmov->tfter+etercmov->vcod...`)
- `ETERCMOV->VFOR` — fornecedor/terceiro consignante

### Rotinas .prg relevantes
- `conf_terc.prg` — conferência de estoque de terceiros (concilia `ECADMOV` com movimentos de `ETERCMOV`)
- `canc_dev.prg` — cancelamento de devolução ajusta saldo via `ETERCMOV`
- `inventerc.prg` — inventário de mercadoria de terceiros
- `gan_89.prg` — apuração/relatório envolvendo movimento de terceiros
- `ger_ejur.prg`, `safx_manual.prg` — integrações jurídicas/fiscais que também leem `ETERCMOV`

### Observações / Inferências assumidas
- Chave de índice exata (`DbSetOrder(2)`) não pôde ser isolada por completo no trecho varrido; inferida como `VCOD` (+ possivelmente `VFIL`/`VDOCNUM`) pelo padrão de uso em `seek`.

---

## STCONTROLE
**Propósito de negócio:** Controle de recolhimento de ICMS Substituição Tributária (ICMS-ST) sobre notas de entrada — para cada NF de fornecedor/produto, indica se o ST já foi pago (GARE — Guia de Arrecadação Estadual), quando e quanto, permitindo ao relatório fiscal identificar pendências de recolhimento.
**Prefixo de campos:** nenhum (nomes fiscais diretos)
**Chave de consulta / índice principal:** Order(2) = `EMPRESA(1)+FILIAL(2)+CODFOR+NF(9)+SERIE` — `stcontrole->(dbSetOrder(2), dbseek(Str(ERENT->TEMP,1)+ERENT->TFIL+ERENT->TFOR+STR(ERENT->TDOCEXT,9)+ERENT->TSERIE))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | N(1) | Não | Empresa | relst.prg |
| FILIAL | C(2) | Não | Filial | relst.prg |
| CODFOR | C | Não | Código do fornecedor (parte da chave) | relst.prg |
| NF | N(9) | Não | Número da nota fiscal de entrada | relst.prg |
| SERIE | C | Não | Série da NF | relst.prg |
| CODPROD | C | Sim | Código do produto | relst.prg |
| DTEMISSAO | D | Sim | Data de emissão da NF | relst.prg |
| CFOP | C | Sim | CFOP da operação | ganlib4.prg |
| CNPJ | C(14) | Sim | CNPJ do fornecedor | ganlib4.prg |
| CODFORST | C | Sim | Código do fornecedor substituto tributário | ganlib4.prg |
| ALIQICMS / ALIQINTST | N(p,2) | Sim | Alíquota ICMS / alíquota interna ST | ganlib4.prg |
| BASCALCST / BCICMS | N(p,2) | Sim | Base de cálculo ST / base de cálculo ICMS | ganlib4.prg |
| VRICMS / VRIPI | N(p,2) | Sim | Valor de ICMS / IPI | ganlib4.prg |
| VRDESC / VRDESP / VRFRETE / VRSEG | N(p,2) | Sim | Valor de desconto/despesa/frete/seguro | ganlib4.prg |
| VRUNIT | N(p,4) | Sim | Valor unitário | ganlib4.prg |
| VRANTST | N(p,2) | Sim | Valor antecipado de ST pago | relst.prg |
| QTDE | N(p,3) | Sim | Quantidade | ganlib4.prg |
| PEDIDO | C/N | Sim | Pedido de compra vinculado | ganlib4.prg |
| MGST | N(p,2) | Sim | Margem de valor agregado ST (MVA) | ganlib4.prg |
| DTAGENDA / DTPREVISAO | D | Sim | Data de agendamento/previsão de pagamento | ganlib4.prg |
| DTPGTO_ST | D | Sim | Data de pagamento do ST | relst.prg |
| PAGO_ST | L | Sim | Indicador se o ST foi pago (`if stcontrole->pago_st`) | relst.prg |
| GARE | C/L | Sim | Indicador/número da guia GARE (`if stcontrole->gare`) | relst.prg |
| OBSPGTO | C | Sim | Observação de pagamento (contém histórico formatado, `subs(obspgto,1,10)` = origem, `subs(obspgto,12,10)` = complemento) | relst.prg |
| REEMB_ST | N(p,2)/L | Sim | Reembolso de ST | ganlib4.prg |
| FLAGCTB | C/L | Sim | Flag de contabilização | relst.prg |

### Relacionamentos
- `STCONTROLE->(EMPRESA+FILIAL+CODFOR+NF+SERIE)` → `ERENT.(TEMP+TFIL+TFOR+TDOCEXT+TSERIE)` — nota fiscal de entrada
- `STCONTROLE->CODPROD` → `MAT`/`ERECOMP` — produto/item da nota

### Rotinas .prg relevantes
- `relst.prg` — relatório de Substituição Tributária (consolida pagamento de ST por NF/produto)
- `relsupplyst.prg` — relatório de suprimentos/ST
- `ganlib4.prg` — funções de apoio para gravação/consulta de STCONTROLE

### Observações / Inferências assumidas
- O texto de `OBSPGTO` é tratado como campo de largura fixa com sub-segmentos manipulados por `Subs()` (origem em 1-10, complemento a partir de 12) — sugere possível uso de campo único formatado ao invés de campos separados (padrão legado comum no sistema).

---

## NFEIMPORTA
**Propósito de negócio:** Importação de retorno de **RPS/NFS-e** (Nota Fiscal de Serviço Eletrônica) — arquivo de retorno da prefeitura/emissor de NFS-e contendo o número da NFS-e definitivo, situação (autorizada/cancelada), valores de ISS e dados do tomador, usado para baixar/atualizar `FNFSERV` (nota fiscal de serviço) após emissão do RPS.
**Prefixo de campos:** `n`
**Chave de consulta / índice principal:** Chave lógica de busca (via `seek`) = `NFIR(1) + NFILIAL + STR(NNUMRPS,6) + NSERIERPS` [INFERÊNCIA — `DbSetOrder` explícito não localizado no trecho varrido, mas a expressão de `seek` está clara em `manut_rps.prg:1110`].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NEMPRESA | N(1) | Não | Empresa | manut_rps.prg |
| NFILIAL | C(2) | Não | Filial | manut_rps.prg |
| NNUMRPS | N(6) | Não | Número do RPS (parte da chave) | manut_rps.prg |
| NSERIERPS | C | Não | Série do RPS (parte da chave) | manut_rps.prg |
| NNFE | N | Sim | Número da NFS-e definitiva atribuída (grava em `FNFSERV->FNFE`) | manut_rps.prg |
| NFNE_CANC (via NNFE quando cancelada) | N | Sim | NF cancelada (mesmo campo `NNFE`, gravado em `FNFE_CANC` quando `NSITNF="C"`) | manut_rps.prg |
| NSITNF | C(1) | Sim | Situação da nota (`"C"` = cancelada) | manut_rps.prg |
| NDATA / NHORA | D / C | Sim | Data/hora de emissão da NFS-e | manut_rps.prg |
| NDATAINI / NDATAFIM | D | Sim | Período do lote de importação | manut_rps.prg |
| NDTACANC | D | Sim | Data de cancelamento | nfeimporta fields |
| NDTAEMIRPS | D | Sim | Data de emissão do RPS original | nfeimporta fields |
| NDTAQUITNF | D | Sim | Data de quitação da NF | nfeimporta fields |
| NSERIENFE | C | Sim | Série da NFS-e | manut_rps.prg |
| NCODAUT | C | Sim | Código de autenticação/autorização | manut_rps.prg |
| NCODSERVNF | C | Sim | Código do serviço na NF | nfeimporta fields |
| NVLSERVICO | N(p,2) | Sim | Valor do serviço | nfeimporta fields |
| NALIQUOTA | N(p,2) | Sim | Alíquota do ISS | nfeimporta fields |
| NISS / NISSRETIDO | N(p,2) / C/L | Sim | Valor do ISS / indicador de ISS retido | nfeimporta fields |
| NVLISS | N(p,2) | Sim | Valor de ISS calculado | nfeimporta fields |
| NVLDEDUCAO | N(p,2) | Sim | Valor de dedução da base de ISS | nfeimporta fields |
| NTRIBUTAC | C | Sim | Tipo de tributação | nfeimporta fields |
| NOPSIMPLES | C/L | Sim | Optante pelo Simples Nacional | nfeimporta fields |
| NSITUAC | C | Sim | Situação complementar | nfeimporta fields |
| NINCPFCNPJ / NCPFCNPJ / NCPFCNPJP | C | Sim | CPF/CNPJ (prestador/tomador) | nfeimporta fields |
| NRAZAOP / NRSOCIALT | C | Sim | Razão social do prestador/tomador | nfeimporta fields |
| NENDERECOP / NENDERT / NCOMPLP / NCOMPLT | C | Sim | Endereço/complemento (prestador/tomador) | nfeimporta fields |
| NNUMEROP / NNUMENDERT | N/C | Sim | Número do endereço (prestador/tomador) | nfeimporta fields |
| NBAIRROP / NBAIRROT | C | Sim | Bairro (prestador/tomador) | nfeimporta fields |
| NCIDADEP / NCIDADET | C | Sim | Cidade (prestador/tomador) | nfeimporta fields |
| NCEPP / NCEPT | C | Sim | CEP (prestador/tomador) | nfeimporta fields |
| NUFP / NUFT | C(2) | Sim | UF (prestador/tomador) | nfeimporta fields |
| NEMAILP / NEMAILT | C | Sim | E-mail (prestador/tomador) | nfeimporta fields |
| NNUMGUIA | C | Sim | Número da guia de recolhimento | nfeimporta fields |
| NVERSAOARQ | C | Sim | Versão do layout do arquivo importado | nfeimporta fields |
| NARQUIVO | C | Sim | Nome do arquivo de retorno importado | nfeimporta fields |

### Relacionamentos
- `NFEIMPORTA->(NFILIAL+NNUMRPS+NSERIERPS)` → `FNFSERV.(FILIAL+RPS+SERIE)` — RPS de origem
- Grava resultado em `FNFSERV->FNFE` / `FNFSERV->FNFE_CANC` / `FNFSERV->FDTEMISNFE`

### Rotinas .prg relevantes
- `manut_rps.prg` (função `ger_rps`) — geração de RPS e posterior importação/baixa do retorno de NFS-e, atualizando `FNFSERV`

### Observações / Inferências assumidas
- Campo `NNFE` é reaproveitado tanto para o número da NFS-e válida quanto, indiretamente, para identificar cancelamento (via `NSITNF="C"`, gravando em `FNFE_CANC` do lado de `FNFSERV`).

---

## PISCOENT
**Propósito de negócio:** Parametrização de PIS/COFINS na **entrada** de mercadorias — tabela de regras fiscais por CFOP + linha de produto + produto + tipo de movimento + indicador Suframa, retornando CST e alíquotas de PIS/COFINS a aplicar, com suporte a curingas ("TT") para linha/produto genéricos.
**Prefixo de campos:** nenhum
**Chave de consulta / índice principal:** Order(1) = `CFOP(5)+LINHA+PROD+TIPOMOV+SUFRAMA("S"/"N")`, com fallback em cascata testando curinga `"TT"` em `PROD`, depois em `LINHA`, depois em ambos.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CFOP | C(5) | Não | CFOP da operação de entrada (parte da chave) | ganlib3.prg |
| LINHA | C | Não | Linha de produto (aceita curinga `"TT"`) | ganlib3.prg |
| PROD | C | Não | Código do produto (aceita curinga `"TT"`) | ganlib3.prg |
| TIPOMOV | C | Não | Tipo de movimento (aceita curinga `"TT"`) | ganlib3.prg |
| SUFRAMA | C(1) | Não | Indicador de operação Suframa (`"S"/"N"`) | ganlib3.prg |
| CSTPIS | C(2) | Sim | CST do PIS resultante | ganlib3.prg |
| ALIQPIS | N(p,4) | Sim | Alíquota do PIS | ganlib3.prg |
| CSTCOFINS | C(2) | Sim | CST do COFINS resultante | ganlib3.prg |
| ALIQCOFINS | N(p,4) | Sim | Alíquota do COFINS | ganlib3.prg |
| CSTPC435 / CSTPC436 / CSTPC437 | C | Sim | Códigos complementares (concatenados em `PisCoent`) — provavelmente relativos aos registros C435/C436/C437 do SPED Fiscal/Contribuições [INFERÊNCIA] | ganlib3.prg |

### Relacionamentos
- Conceito compartilhado com `PDEVCOMPITENS->RPISCOSAI` (regra equivalente para saída/devolução)
- Consultado a partir de `FRSAID->STIPDOC` (verifica se a NF de origem é tipo `"RU"` — bonificação — para zerar crédito de PIS/COFINS)

### Rotinas .prg relevantes
- `ganlib3.prg` (e variantes `ganlib3_new.prg`, `ganlib3_old.prg`) — função central de cálculo de PIS/COFINS na entrada, consultada por diversos módulos fiscais
- `gan_467.prg` / `gan_467_old.prg` — módulo de Contabilidade/Fiscal/Suprimentos que aciona o cálculo

### Observações / Inferências assumidas
- Os campos `CSTPC435`/`436`/`437` têm nomenclatura sugestiva de registros do SPED (blocos C435-C437, relativos a itens/CFOP do PIS/COFINS), mas isso não está confirmado por comentário no código — marcado como inferência.

---

## EFICHATR
**Propósito de negócio:** Ficha de triagem WMS (armazém) — controla a movimentação física de itens entre posições (rua/box) durante o processo de triagem, com checklist de conferência, vinculada à ficha técnica de assistência técnica (EATEC).
**Prefixo de campos:** nenhum
**Chave de consulta / índice principal:** Order(1) = `STR(FICHA_TR,10)`. Order(2) = `FFIR+STATUS+DTOS(DATA_INI)` (filial+status+data). Order(3) = `STR(FICHA_TEC,10)`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | N(1) | Não | Empresa | gan_1.prg |
| FILIAL | C(2) | Não | Filial | gan_1.prg |
| FICHA_TR | N(10) | Não | Número da ficha de triagem (chave order 1) | gan_1.prg |
| FICHA_TEC | N(10) | Sim | Número da ficha técnica associada (FK EATEC, chave order 3) | gan_1.prg |
| STATUS | C | Sim | Status da ficha de triagem | gan_1.prg |
| CODPRO | C | Sim | Código do produto | efichatr fields |
| NSERIE | C | Sim | Número de série do item | efichatr fields |
| QTE | N(p,3) | Sim | Quantidade | efichatr fields |
| RUA_ORI / BOX_ORI | C | Sim | Rua/box de origem | efichatr fields |
| RUA_DEST / BOX_DEST | C | Sim | Rua/box de destino | efichatr fields |
| DATA_INCL / HORA_INCL | D / C | Sim | Data/hora de inclusão | efichatr fields |
| DATA_EFET / HORA_EFET | D / C | Sim | Data/hora de efetivação | efichatr fields |
| USR_INCL / USR_EFET | C | Sim | Usuário de inclusão / efetivação | efichatr fields |
| MOTIVO | C | Sim | Motivo da triagem/movimentação | efichatr fields |
| POSSUICHK | C(1) | Sim | Indicador se possui checklist (`"S"/"N"`) | gan_1.prg |
| CHECKLIST | N | Sim | Número/código do checklist (FK para `FTROCAS`: `ftrocas->(DbSeek(Str(nFir,1)+Str(checklist,9)))`) | gan_1.prg |
| OBS1..OBS4 | C | Sim | Observações (até 4 campos) | efichatr fields |

### Relacionamentos
- `EFICHATR->FICHA_TEC` → `EATEC.ANUM_FICHA` — ficha técnica associada
- `EFICHATR->CHECKLIST` → `FTROCAS` (quando `POSSUICHK="S"`)
- `EFICHATR->STATUS` → `EFICHAST` (tabela de descrição de status, fora do escopo) — `efichast->(DbSeek(efichatr->status))`

### Rotinas .prg relevantes
- `gan_1.prg` — tela principal de gestão de fichas de triagem WMS (módulo Estoque/Preço/Custos)
- `ganlib2.prg`, `ganlib3.prg`, `lib_wms.prg` — funções de apoio WMS

### Observações / Inferências assumidas
- Nome "EFICHATR" = "E(stoque) FICHA de TRiagem" [INFERÊNCIA baseada no padrão de nomenclatura do módulo].

---

## RHLIBTAC
**Propósito de negócio:** Cadastro de **liberações/exceções ao controle de ponto (TAC)** — permite dispensar, por filial ou por funcionário (crachá) e período, a exigência de registro de ponto eletrônico (TAC = sistema de terminal de controle de acesso/ponto integrado via arquivos, ver `RHINTEGRATOR.PRG`).
**Prefixo de campos:** nenhum
**Chave de consulta / índice principal:** Order(1) = `TIPO("TAC"/"HEX") + FILIAL(2)` (exceção por filial). Order(2) = `TIPO + STRZERO(CRACHA,6) + DTOS(DTINICIO)` (exceção por funcionário).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TIPO | C(3) | Não | Tipo de regra (`"TAC"` ou `"HEX"` observados; parte da chave) | ganlib3.prg |
| FILIAL | C(2) | Sim | Filial da exceção (quando aplicável a toda a filial) | ganlib3.prg |
| CRACHA | N(6) | Sim | Número do crachá do funcionário (quando exceção individual) | ganlib3.prg |
| DTINICIO / DTFIM | D | Sim | Período de vigência da liberação | ganlib3.prg |
| HRINICIO / HRFIM | C | Sim | Horário de vigência (quando aplicável) | ganlib3.prg |
| TAC | L | Sim | Resultado/flag da regra (`.T.`/`.F.` — libera ou não do TAC) | ganlib3.prg |
| MOTIVO | C | Sim | Motivo da liberação | ganlib3.prg |
| DTCONFIG / HRCONFIG | D / C | Sim | Data/hora em que a regra foi configurada | ganlib3.prg |
| USERCONFIG | C | Sim | Usuário que configurou a regra | ganlib3.prg |
| SR_RECNO | N | Não | Recno técnico (Oracle) | ganlib3.prg |

### Relacionamentos
- `RHLIBTAC->CRACHA` → `RHPONTO.CRACHA` (mesmo domínio de crachá de funcionário)
- `RHLIBTAC->FILIAL` → `GANEMP.GFILIAL`

### Rotinas .prg relevantes
- `ganlib3.prg` (e variantes) — função central que verifica se um funcionário/filial está liberado do TAC em uma data
- `monitor_tac.prg` — tela de monitoramento/administração das regras de TAC
- `simulador_tac.prg` — simulador de aplicação das regras de TAC

### Observações / Inferências assumidas
- O significado exato da sigla "TAC" não foi confirmado por comentário explícito; pelo contexto de uso (crachá, ponto eletrônico, integração via arquivos em `/home4/samba/tac/`), refere-se ao sistema/terminal de controle de ponto/acesso. Valor alternativo `"HEX"` também observado como `TIPO`, sem explicação encontrada — marcado como inferência.

---

## RHVEND
**Propósito de negócio:** Saldo de pontos/bônus do vendedor — acumula pontos ganhos por campanhas de incentivo (ex.: Sony, Clube, Natal) e controla quanto já foi usado/resgatado, usado no PDV para limitar descontos/benefícios concedidos com pontos de campanha.
**Prefixo de campos:** `h`
**Chave de consulta / índice principal:** Chave lógica = `HVEND` (código do vendedor), possivelmente `HEMP+HFIL+HVEND` [INFERÊNCIA — `DbSetOrder`/`DbSeek` explícitos não localizados no trecho varrido; acesso predominante via `locate for`/SQL direto].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| HEMP / HFIL | N(1) / C(2) | Não | Empresa/Filial do vendedor | gan_89.prg |
| HVEND | C | Não | Código do vendedor (chave) | gan_89.prg |
| HNOM | C | Sim | Nome do vendedor | rhvend fields |
| HNIVEL | N/C | Sim | Nível do vendedor (usado em `seek rhvend->hnivel`) | gan_467.prg |
| HLINHA | C | Sim | Linha de produto do vendedor | rhvend fields |
| HPGANHO | N(p,2) | Sim | Total de pontos/valor ganho em campanhas | gan_23f.prg |
| HPUSADO | N(p,2) | Sim | Total de pontos/valor já usado | caixa_lib.prg, gan_23f.prg |
| HPCLUBELG | N(p,2) | Sim | Pontos do "Clube" elegíveis | gan_23f.prg |
| HPSONY | N(p,2) | Sim | Pontos da campanha Sony | gan_23f.prg |
| HPGNATAL | N(p,2) | Sim | Pontos ganhos campanha de Natal | gan_23f.prg |
| HPUS_NATAL | N(p,2) | Sim | Pontos usados da campanha de Natal | gan_23f.prg |
| HPPONTOS | N(p,2) | Sim | Pontos gerais acumulados | gan_23f.prg |
| HPUS_VR | N(p,2) | Sim | Pontos usados como vale-refeição/VR [INFERÊNCIA] | rhvend fields |
| HPBXMANUAL | N(p,2) | Sim | Baixa manual de pontos (ajuste) | gan_23f.prg |
| HPDT | D | Sim | Data de referência do saldo | rhvend fields |
| RHSONY | C/L | Sim | Indicador de participação na campanha Sony | rhvend fields |

### Relacionamentos
- `RHVEND->HVEND` → `RHVENDED.VVEND` — período(s) de vínculo do vendedor a linhas de produto
- `RHVEND->HVEND` → `FRSAID.SVEND` — vendas realizadas pelo vendedor (usadas para debitar `HPUSADO` no fechamento do PDV)
- `RHVEND->HFIL` → `GANEMP.GFILIAL`

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — PDV debita `HPUSADO` ao aplicar desconto/benefício com pontos
- `gan_23f.prg` — apuração e uso de pontos de campanha (Sony, Clube, Natal) no fechamento de venda
- `campanha_apur.prg` — apuração de campanhas de incentivo a vendedores
- `gan_467.prg` — módulo fiscal/contábil consulta nível do vendedor
- `mpoint.prg` — pontuação de vendedor (M-Point / programa de pontos)

### Observações / Inferências assumidas
- Não foi localizado `DbSetOrder`/`DbSeek` explícito com prefixo de alias para `RHVEND`; presume-se acesso via `locate for` (varredura sequencial) ou posicionamento prévio por outra rotina — chave apresentada é inferência baseada no padrão de campos (HVEND como identificador natural).

---

## RHVENDED
**Propósito de negócio:** Histórico de vinculação de vendedor a linha de produto/tabela de preço por período — permite que um mesmo código de vendedor tenha vigências diferentes de linha/tabela ao longo do tempo (ex.: para fins de apuração de comissão por período).
**Prefixo de campos:** `v`
**Chave de consulta / índice principal:** Order(1) = `VEMP(1) + VVEND` — `rhvended->(DbSetOrder(1), DbSeek(Str(nFir,1)+ccodVendedor))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| VEMP | N(1) | Não | Empresa (chave) | bl_rotinas.prg |
| VVEND | C | Não | Código do vendedor (chave) | bl_rotinas.prg, cad_func_rm.prg |
| VLIN | C | Sim | Linha de produto vinculada | rhvended fields |
| VTAB | C | Sim | Tabela de preço/comissão vinculada | rhvended fields |
| VDTINI | D | Não | Data de início de vigência | bl_rotinas.prg |
| VDTFIM | D | Sim | Data de fim de vigência (nulo = vigente) | bl_rotinas.prg |

### Relacionamentos
- `RHVENDED->VVEND` → `RHVEND.HVEND` — vendedor
- `RHVENDED->VEMP` → `GANEMP.GEMP`

### Rotinas .prg relevantes
- `bl_rotinas.prg` — geração de boletins/templates que consultam vigência de linha do vendedor por período (inclui migração para consulta via SQL/Oracle)
- `cad_func_rm.prg` — cadastro de funcionário/RH (vínculo vendedor)
- `campanha_apur.prg` — apuração de campanha por vendedor/linha/período
- `ss_gan_menu_perfil.prg` — perfil de menu vinculado ao vendedor
- `ger_mail_mc.prg` — geração de e-mail (MC) usando dados do vendedor

### Observações / Inferências assumidas
- Consulta SQL equivalente encontrada em `bl_rotinas.prg` confirma a semântica de vigência: `WHERE vemp = ? AND vvend = ? AND vdtini <= ? AND (vdtfim IS NULL OR vdtfim >= ?)`.

---

## RHPONTO
**Propósito de negócio:** Registro de marcações de ponto eletrônico dos funcionários (entrada/saída), integrado via arquivos vindos de terminais TAC (compartilhamento `/home4/samba/tac/{prod|dev}/`, processado por `RHINTEGRATOR.PRG`).
**Prefixo de campos:** nenhum
**Chave de consulta / índice principal:** Order(1) = `STRZERO(CRACHA,6) + DTOS(DATA) + STR(HORA,10,0) + TIPO`. Order(3) = `DATA` (usado para expurgo de registros com mais de 30 dias).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CRACHA | N(6) | Não | Número do crachá do funcionário (parte da chave) | ganlib3.prg, monitor_tac.prg |
| DATA | D | Não | Data da marcação (parte da chave; usada para expurgo após 30 dias) | ganlib3.prg, rhintegrator.prg |
| HORA | N | Não | Hora da marcação (armazenada numericamente, formatada via `Str(hora,10,0)`) | ganlib3.prg |
| TIPO | C | Não | Tipo de marcação (entrada/saída/intervalo) | ganlib3.prg |
| OBSERVACAO | C | Sim | Observação da marcação | rhponto fields |
| DESCARTADA | L | Sim | Indicador se a marcação foi descartada/invalidada (`.T.`/`.F.`) | rhintegrator.prg |

### Relacionamentos
- `RHPONTO->CRACHA` → `RHLIBTAC.CRACHA` — regras de exceção aplicáveis ao funcionário
- `RHPONTO->CRACHA` → cadastro de funcionário (RH, fora do escopo) via crachá

### Rotinas .prg relevantes
- `rhintegrator.prg` — processo batch que lê arquivos do terminal TAC (samba share) e grava/atualiza `RHPONTO`, expurgando registros com mais de 30 dias
- `ganlib3.prg` — funções de apoio de consulta/gravação de ponto
- `monitor_tac.prg` — tela de monitoramento das marcações de ponto/TAC
- `simulador_tac.prg` — simulação de regras de ponto

### Observações / Inferências assumidas
- Tipo exato do campo `HORA` (numérico vs. caractere) inferido pelo uso em `Str(_nHoraPonto,10,0)` dentro da expressão de chave — sugere armazenamento numérico (possivelmente HHMMSS ou segundos desde meia-noite).
- Retenção de 30 dias confirmada em `rhintegrator.prg:367` (`if rhponto->data <= date()-30` seguido de exclusão/expurgo).

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    EATEC ||--o{ EATEC_LOG : "historico de eventos (ANUM_FICHA)"
    EATEC ||--o| EATEC_R : "arquivamento/historico (ANUM_FICHA)"
    EATEC_LOG }o--|| EATEC_R : "fallback quando ficha arquivada"
    EATEC ||--o{ EFICHATR : "ficha tecnica de triagem WMS (FICHA_TEC)"
    EATEC ||--o{ PDEVCOMP : "devolucao originada de AT (SFICHATEC)"
    EATEC }o--|| MAT : "produto+serie (ACOD+ANSERIE)"
    EATEC }o--|| SCADGER : "cliente (ACLI)"

    PDEVCOMP ||--o{ PDEVCOMPITENS : "itens do pedido de devolucao"
    PDEVCOMPITENS }o--|| PISCOENT : "regra PIS/COFINS equivalente (conceitual)"

    EXTPESQ ||--o{ DETEXTPESQ : "detalhe de filtros (fora do escopo)"
    EXTPESQ }o..o{ SCADGER : "filtros de cliente/CEP/UF"

    FCORREIO }o--|| FRSAID : "objeto postal vinculado a NF de expedicao"

    LOG_CLI }o--|| SCADGER : "auditoria de alteracao de cliente"

    FOPECEL ||--o{ EDADOSINP : "operadora referenciada em campanhas (conceitual)"

    CTRLARQM }o--|| GANEMP : "filial/CD"

    STCONTROLE }o--|| ERENT : "NF de entrada (EMPRESA+FILIAL+CODFOR+NF+SERIE)"

    NFEIMPORTA }o--|| FNFSERV : "retorno de RPS/NFS-e (FILIAL+NUMRPS+SERIERPS)"

    ETERCMOV }o--|| ECADMOV : "saldo de estoque de terceiros"

    EFABRIC ||--o{ MAT : "fabricante do produto (FCOD = prefixo MFAB)"

    RHLIBTAC }o--|| RHPONTO : "excecoes de TAC por cracha"
    RHVENDED }o--|| RHVEND : "vinculo vendedor-linha por periodo (VVEND=HVEND)"
    RHVEND }o--|| FRSAID : "vendas do vendedor (SVEND)"

    EATEC {
        number AEMP
        string AFIL
        number ANUM_FICHA
        number ACOD
        string ANSERIE
        string ACLI
        string AST_FICHA
    }
    EATEC_LOG {
        number ANUM_FICHA
        number ASEQ_LOG
        number AEV_FICHA
        string AST_FICHA
    }
    EATEC_R {
        number ANUM_FICHA
        number ACOD
        string ANSERIE
    }
    EXTPESQ {
        number ID_PESQ PK
        string STATUS
        date DT_AGENDA
        date FDTINIPER
        date FDTFIMPER
    }
    FCORREIO {
        number SNUMREG PK
        string SOBJCORR
        date VALIDADE
        string SFILOBJ
    }
    LOG_CLI {
        string LCOD
        string LCAMPO
        string LDE
        string LPARA
    }
    FOPECEL {
        string FOPER PK
        number FCOMISPOS
        number FCOMISPRE
    }
    PDEVCOMP {
        number SEMP
        string SFIL
        number SNUMDOC PK
        number SFICHATEC FK
    }
    PDEVCOMPITENS {
        number RSEMP
        string RSFIL
        number RSDOC
        string RSCOD
    }
    EDADOSINP {
        string MCODS FK
        string MCOD_CAMP
        date MDTENVIO
    }
    EFABRIC {
        string FCOD PK
        string FNOM
    }
    ETERCMOV {
        number VEMP
        string VFIL
        string VCOD
        string VES
    }
    CTRLARQM {
        number EMPRESA
        string FILIAL
        string CODTRA
        string CHAVE PK
    }
    STCONTROLE {
        number EMPRESA
        string FILIAL
        string CODFOR
        number NF
        string SERIE
        logical PAGO_ST
    }
    NFEIMPORTA {
        number NEMPRESA
        string NFILIAL
        number NNUMRPS
        string NSERIERPS
        number NNFE
    }
    PISCOENT {
        string CFOP PK
        string LINHA PK
        string PROD PK
        string TIPOMOV PK
        string SUFRAMA PK
        string CSTPIS
        number ALIQPIS
    }
    EFICHATR {
        number FICHA_TR PK
        number FICHA_TEC FK
        string STATUS
    }
    RHLIBTAC {
        string TIPO
        string FILIAL
        number CRACHA
        logical TAC
    }
    RHVEND {
        string HVEND PK
        number HPGANHO
        number HPUSADO
    }
    RHVENDED {
        number VEMP
        string VVEND FK
        date VDTINI
        date VDTFIM
    }
    RHPONTO {
        number CRACHA
        date DATA
        number HORA
        string TIPO
        logical DESCARTADA
    }
```
