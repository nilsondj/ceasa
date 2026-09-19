# Domínio 6 — Cadastros de Cliente, Fornecedor, Empresa/Filial e Geografia

> Reconstruído por engenharia reversa do código-fonte `.prg` (xHarbour/Harbour, ~1436 arquivos na raiz
> de `gan2`), sem acesso a DDL Oracle. Metodologia: grep de `ALIAS->CAMPO`, `DbSetOrder`/`DbSeek` e
> comparação cruzada com `docs-claude/appendix/_consolidado_analises_legadas.md` (análises técnicas
> já validadas em produção), usado como fonte primária onde havia sobreposição. Campos e tipos não
> confirmados por evidência direta estão marcados **[INFERÊNCIA]**.

## Tabelas deste domínio

| Tabela | Propósito resumido | Arquivos que referenciam |
|---|---|---|
| SCADGER | Cadastro geral de clientes/fornecedores (pessoa física e jurídica) — tabela central do sistema | 371 |
| GANEMP | Cadastro de empresas/filiais (lojas, CDs) | 289 |
| GANSENHA | Cadastro de usuários/funcionários do sistema (login, senha, nível de acesso) | 211 |
| SCADCID | Cadastro de cidades | 174 |
| SCADGERE | Endereços de entrega alternativos do cliente (múltiplos endereços por cliente) | 83 |
| ECADMOV | Cadastro de tipos de movimento (documento fiscal/estoque) | 72 |
| SCADGERC | Complemento de cadastro do cliente/fornecedor (contatos, e-mails) | 62 |
| SCADDNE | Base DNE (Diretório Nacional de Endereços dos Correios) — CEP → logradouro/bairro/cidade | 46 |
| ECADNCM | Cadastro de NCM (Nomenclatura Comum do Mercosul) por produto | 41 |
| ECADECF | Cadastro de equipamentos fiscais (ECF/impressora fiscal) por filial | 14 |
| CHAMADOCRM | Chamados/ocorrências de CRM/SAC vinculados a cliente, pedido e NF | 14 |
| SCADIBGE | Cadastro de códigos IBGE de município | 15 |
| ECADREP | Percentual de representatividade/custo de produto por UF (rateio de frete/ICMS-ST) | 9 |
| CONHEC | Conhecimento de Transporte (CT-e) — frete de transportadoras | 9 |

---

## SCADGER
**Propósito de negócio:** Cadastro geral de pessoas — reúne clientes, fornecedores, transportadoras e
representantes em uma única tabela (campo `RPESSOA` distingue Física/Jurídica; o "papel" da pessoa —
cliente, fornecedor, transportadora — é definido pelo contexto de uso, não por um campo de tipo
explícito encontrado no código). É a tabela mais referenciada do domínio (371 arquivos) e uma das mais
usadas do sistema inteiro — praticamente todo módulo fiscal, financeiro e de vendas faz `DbSeek` nela.
**Prefixo de campos:** `R` (maioria); alguns campos mais recentes não seguem o prefixo (`ATIV_ECOM`,
`BLOQ`, `BLOQ_PG`, `SEMIT_NFE`, `SNOMEREAL`, `RB2B_REGESP`).
**Chave de consulta / índice principal:** Ordem 1 = `RCOD` (código do cliente/fornecedor/transportadora,
alfanumérico). Ordens adicionais confirmadas por `DbSetOrder`+`DbSeek` no código:
- Ordem 1 → `RCOD`
- Ordem 2 → `RNOM` (busca por nome/razão social)
- Ordem 3 → `RCGC` (busca por CNPJ/CPF)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RCOD | CHAR (tam. não confirmado) | Não (PK, ordem 1) | Código do cliente/fornecedor/transportadora | Código (`DbSeek`, uso massivo) |
| RNOM | CHAR (tam. não confirmado) | Não | Nome/Razão social | Código (ordem 2) |
| RNOM_C | CHAR | Sim | Nome reduzido/comercial (`cNomeReduz`) | `apilg.prg:719` |
| RNOM_S | CHAR | Sim | Nome social (pessoa física) | `ganlib1.prg:46035` — "Inclusão do Nome Social" |
| RCGC | CHAR(15 aprox., exibido com 19 no relatório) | Sim | CNPJ ou CPF | Código (ordem 3); `bol_registro.prg:314` |
| RPESSOA | CHAR(1) | Não | Tipo de pessoa: `F`=Física, `J`=Jurídica | `extdados.prg`, `RpsXml()` |
| RINSC | CHAR | Sim | Inscrição Estadual (ou RG) | `api-printer.prg:313` |
| RINSCMUN | CHAR | Sim | Inscrição Municipal; contém `"ISENT"` quando isento | `RpsXml()` (consolidado) |
| RCNAE | CHAR | Sim [INFERÊNCIA] | Código CNAE | Lista de campos únicos |
| RSIMPLES | CHAR/LOGICAL [INFERÊNCIA] | Sim | Optante pelo Simples Nacional | Lista de campos únicos |
| RSUFRAMA | CHAR [INFERÊNCIA] | Sim | Inscrição SUFRAMA (Zona Franca de Manaus) | Lista de campos únicos |
| RSIT_RF | CHAR [INFERÊNCIA] | Sim | Situação cadastral na Receita Federal | Código |
| RSITRFDESC | CHAR [INFERÊNCIA] | Sim | Descrição da situação cadastral RF | Código |
| RDTS_RF | DATE | Sim | Data da situação cadastral RF | `cad_func_rm.prg:978` (`CTOD`) |
| RSTSIE_STG | CHAR | Sim | Situação cadastral no SINTEGRA/SIEG (`sintegraSituation.code`) | `api-customer.prg:277` |
| RTLOGR | CHAR | Sim | Tipo de logradouro (Rua, Av., etc.) — endereço principal | `RpsXml()` |
| RLOGR | CHAR | Sim | Logradouro — endereço principal | `RpsXml()` |
| RNUMERO | CHAR | Sim | Número do endereço (default "1" se vazio) | `RpsXml()` |
| RCOMPLEM | CHAR | Sim | Complemento do endereço | `RpsXml()` |
| RBAIR | CHAR | Sim | Bairro | `RpsXml()` |
| RCEP | CHAR(8 aprox.) | Sim | CEP do endereço principal | Código (`Format_CEP`) |
| RCID | NUMBER(6) | Sim | Código da cidade — FK para `SCADCID.DCOD` | `Str(scadger->rcid,6)` em múltiplos arquivos |
| RTEL | CHAR | Sim | Telefone | `RpsXml()` |
| RCEL | CHAR [INFERÊNCIA] | Sim | Celular | Lista de campos únicos |
| RFAX | CHAR [INFERÊNCIA] | Sim | Fax | Lista de campos únicos |
| RCONTAC | CHAR | Sim | Nome do contato | `caixa_lib.prg:4465` |
| RPREF | CHAR | Sim | Ponto de referência do endereço | `api-printer.prg:321` |
| — Endereço de cobrança (sufixo CB) — | | | | |
| RTLOGRCB | CHAR | Sim | Tipo logradouro — cobrança | Lista de campos únicos |
| RLOGRCB | CHAR | Sim | Logradouro — cobrança | Lista de campos únicos |
| RNUMEROCB | CHAR | Sim | Número — cobrança | Lista de campos únicos |
| RCOMPLEMCB | CHAR | Sim | Complemento — cobrança | Lista de campos únicos |
| RBAIRCB | CHAR | Sim | Bairro — cobrança | Lista de campos únicos |
| RCEPCB | CHAR | Sim | CEP — cobrança | Lista de campos únicos |
| RCIDCB | NUMBER [INFERÊNCIA] | Sim | Cidade — cobrança (provável FK SCADCID) | Lista de campos únicos |
| RENDCB | CHAR | Sim | Endereço de cobrança (texto livre, `StreetName`) | `apilg.prg:729` |
| — Endereço de entrega (sufixo ET) — | | | | |
| RTLOGRET | CHAR | Sim | Tipo logradouro — entrega | `api-order.prg:406` |
| RLOGRET | CHAR | Sim | Logradouro — entrega | `ajusta_nfe_tz.prg:322` |
| RNUMEROET | CHAR | Sim | Número — entrega | `ajusta_nfe_tz.prg:322` |
| RCOMPLEMET | CHAR | Sim | Complemento — entrega | `ajusta_nfe_tz.prg:323` |
| RBAIRET | CHAR | Sim | Bairro — entrega | `ajusta_nfe_tz.prg:324` |
| RCEPET | CHAR | Sim | CEP — entrega | `ajusta_nfe_tz.prg:325` |
| RCIDET | NUMBER [INFERÊNCIA] | Sim | Cidade — entrega (provável FK SCADCID) | `emiss_nfcompl.prg:3810` |
| RENDET | CHAR | Sim | Endereço de entrega (texto livre) | `apilg.prg:737`, `api-order.prg:406` |
| RTIPIMOENT | CHAR [INFERÊNCIA] | Sim | Tipo de imóvel — entrega (casa/apto) | `emiss_nfcompl.prg:3810` |
| RTIPIMOVEL | CHAR | Sim | Tipo de imóvel — endereço principal; FK textual para `CADIMOVEL.DESCRICAO` | `api-customer.prg:191-192` |
| RENDER | CHAR | Sim | Campo de endereço genérico usado como fallback de `RENDCB` | `cad_func_rm.prg:924`, `api-order-admin.prg:119` |
| RBLOQ | CHAR(1) | Sim | Bloqueio financeiro: `"S"`=bloqueado | `caixa_lib.prg:8785` — impede devolução/venda |
| RBLOQ_PG | CHAR/LOGICAL [INFERÊNCIA] | Sim | Bloqueio de pagamento | Lista de campos únicos |
| RBLOQM | CHAR/LOGICAL [INFERÊNCIA] | Sim | Bloqueio de monitoramento (Serasa?) | Lista de campos únicos |
| RLIMCRED | NUMBER (precisão não confirmada) | Sim | Limite de crédito | `credito.prg:87`, `apilg.prg:699` |
| RCREDUS | CHAR/NUMBER [INFERÊNCIA] | Sim | Usuário que liberou/alterou o crédito | `cad_func_rm.prg:940` |
| RMONITORA | LOGICAL | Sim | Cliente monitorado (ex.: Serasa) | `apilg.prg:765` |
| RVEND | CHAR | Sim | Código do vendedor vinculado ao cadastro | `ganlib4.prg:15011-15013`, `ger_user_treina.prg:112` — FK textual para `GANSENHA`/tabela de vendedores |
| RSAP | CHAR(1) | Sim | Integrado ao SAP: `"S"`/`"N"` | `gera_cadas.prg:673-676` |
| RORIG | CHAR(1) | Sim | Origem do cadastro (ex.: `"N"`=novo) | `caixa_lib.prg:39287` |
| RB2B_REGESP | LOGICAL | Sim | Regime especial B2B | `ganlib3_new.prg:24112` |
| RNEEDEXPOR | NUMBER (0/1) | Sim | Flag "necessita exportar" (ex.: para SAP) | `cad_func_rm.prg:958`, `ganlib2.prg:36867` |
| RARQFL | CHAR | Sim | Flag de arquivo/processamento (`<>"S"`) | `ganlib4.prg:8399` |
| RAJUSTE | LOGICAL | Sim | Flag de ajuste cadastral pendente | `apilg.prg:757`, `cad_func_rm.prg:959` |
| RSITE | LOGICAL | Sim | Cadastro originado/habilitado no site | `apilg.prg:755` |
| SEMIT_NFE | CHAR | Sim | Emite NF-e: valores observados `"NAO"` | `fornec_s_xml.prg` |
| SEMIT_NFE | | | (fornecedor sem emissão de XML de NF-e) | |
| ATIV_ECOM | CHAR/LOGICAL [INFERÊNCIA] | Sim | Ativo para e-commerce | Lista de campos únicos |
| RCREDIT... (não aplicável) | | | | |
| RDTCAD | DATE | Sim | Data de cadastro | `cad_func_rm.prg:963` |
| RDTGER | DATE | Sim | Data de geração/última geração | `cad_func_rm.prg:947` |
| RDTAPRV | DATE | Sim | Data de aprovação do cadastro | `cad_func_rm.prg:970` |
| RDTCONS | DATE | Sim | Data de consulta (crédito/Serasa) | `ganlib2.prg:58928` |
| RDTSTATUS | DATE | Sim | Data da última alteração de status | `ganlib3.prg:29348-29372` |
| RDTNASC | DATE | Sim | Data de nascimento (pessoa física) | `cad_func_rm.prg:951` |
| RECIVIL | CHAR | Sim | Estado civil | `apilg.prg:754` |
| RSEX | CHAR(1) | Sim | Sexo/gênero (campo inibido em algumas APIs por privacidade) | `api-customer.prg:154,916` |
| RMAE | CHAR | Sim | Nome da mãe | `cad_func_rm.prg:984` |
| RME | CHAR [INFERÊNCIA] | Sim | Flag usado em `IsContribuinte(RPESSOA,RINSC,RME)` — provável regime especial de contribuinte | `api-customer.prg:327` |
| REAN | CHAR | Sim | Código EAN do fornecedor | `edifat.prg:504` |
| RIDAPPLE | CHAR | Sim | Identificador de integração Apple/loja | `ganlib5.prg:10389-10403` |
| RRGOE | CHAR | Sim | RG/Outro documento de identificação (`EmitterOtherDoc`) | `apilg.prg:753` |
| RUSER | CHAR | Sim | Usuário que criou o registro | `apilg.prg:746` |
| RUSERCAD | CHAR | Sim | Usuário de cadastro (default `"LGSYS"` para integrações) | `apilg.prg:702` |
| RUSERSTAT | CHAR | Sim | Usuário da última alteração de status | `ganlib2.prg:68502` |
| RLASTUPD | DATE/DATETIME [INFERÊNCIA] | Sim | Data/hora da última atualização | `ganlib4.prg:20814` |
| RTIPIMOENT/RTIPIMOVEL | (ver acima) | | | |
| BLOQ | CHAR/LOGICAL [INFERÊNCIA] | Sim | Bloqueio genérico (campo curto, provável nova versão de RBLOQ) | Lista de campos únicos |
| BLOQ_PG | CHAR/LOGICAL [INFERÊNCIA] | Sim | Bloqueio de pagamento (idem, sem prefixo R) | Lista de campos únicos |
| RSTATUS | CHAR [INFERÊNCIA] | Sim | Status geral do cadastro | Lista de campos únicos |
| RDTCONS/RDTSTATUS | (ver acima) | | | |

> Observação: a lista de campos únicos extraída via grep também incluiu `RTIPIMOENT`, `RTIPIMOVEL`,
> `SNOMEREAL` (nome de exibição alternativo), `RSTSIE_STG`, `RCREDIT`/`RCREDUS` e outros já cobertos
> acima; campos cujo único uso encontrado foi a lista de ocorrências (sem contexto de atribuição/leitura)
> estão marcados **[INFERÊNCIA]** quanto ao tipo e significado exato.

### Relacionamentos
- `RCOD` ← referenciado por dezenas de tabelas transacionais como cliente/fornecedor/transportadora:
  `FRSAID->SCLI`, `ERENT->TFOR`, `FCARPED->CPRES`, `TMS_LOG_ENVIO_XML` (transportadora), etc.
- `RCID` → `SCADCID.DCOD` (cidade do endereço principal)
- `RCIDCB` / `RCIDET` → `SCADCID.DCOD` (cidade dos endereços de cobrança/entrega) [INFERÊNCIA — mesmo padrão de RCID]
- `RCEP` → base `SCADDNE.CEP` (correção/validação de endereço) — `RetornaCodCidadeDNE(scadger->rcep)`
- 1:N com `SCADGERC` (complemento — e-mails) via `RCOD = SCADGERC.ECOD`
- 1:N com `SCADGERE` (endereços de entrega adicionais) via `RCOD = SCADGERE.RECOD` (+ sequência)
- `RVEND` → tabela de vendedores (provavelmente `GANSENHA` ou tabela específica de vendedor) [INFERÊNCIA]

### Rotinas .prg relevantes
- `ganlib3.prg` — biblioteca principal de regras de cadastro geral (`RpsXml()`, tarefas de status, situação RF)
- `cad_func_rm.prg` — cadastro/atualização de cliente via integração RM (mapeia praticamente todos os campos R*)
- `apilg.prg` — API de integração de cadastro (provável LG/e-commerce), grava e lê `SCADGER` por completo
- `ajusta_nfe_tz.prg` — ajusta timezone/dados de nota fiscal, lê endereço de cobrança/entrega do cliente
- `api-customer.prg` — API REST de cliente (expõe/recebe campos de endereço, contribuinte, gênero)
- `caixa_ecf.prg` / `caixa_lib.prg` — PDV: busca cliente por código, nome ou CPF/CNPJ (ordens 1/2/3), valida bloqueio
- `credito.prg` — zera limite de crédito
- `extdados.prg` — extração de base de clientes para campanhas (filtra por bloqueio, CEP, cidade, tipo de pessoa)

### Observações / Inferências assumidas
- SCADGER acumula três papéis de negócio (cliente, fornecedor, transportadora) na mesma tabela — não
  há campo de "tipo de papel" explícito encontrado; o papel é definido pelo módulo/contexto que faz o
  `DbSeek`.
- Muitos campos de e-mail e telefone secundário ficam em `SCADGERC`, não em `SCADGER`.
- O prefixo de campo é majoritariamente `R`, mas cerca de 6 campos recentes (SEMIT_NFE, ATIV_ECOM,
  BLOQ, BLOQ_PG, RB2B_REGESP, SNOMEREAL) quebram a convenção — indício de evolução incremental do
  schema ao longo dos anos sem padronização.
- Tipos numéricos de campos monetários/percentuais (ex. `RLIMCRED`) não têm precisão/escala confirmada
  no código (nenhum `DbStruct`/DDL disponível); listados como `NUMBER (precisão não confirmada)`.

---

## GANEMP
**Propósito de negócio:** Cadastro de empresas e filiais (lojas físicas, centros de distribuição,
shoppings/e-commerce) — inclui dados fiscais da filial (CNPJ, IE), endereço, parâmetros operacionais
(estoque mínimo, horário de funcionamento) e parâmetros de integração com marketplace/shopping
("Shop", ligado a comissão/FTP/percentual de repasse).
**Prefixo de campos:** `G`.
**Chave de consulta / índice principal:**
- Ordem 1 → `STR(GCOD,1) + GFILIAL` (empresa + filial) — chave composta usada em praticamente todo `DbSeek`
- Ordem 2 → `GTAB` (busca por código de tabela de preço/loja associada)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| GCOD | NUMBER(1) | Não (parte da PK) | Código da empresa | `Str(GANEMP->GCOD,1)` em múltiplos arquivos |
| GFILIAL | CHAR (até 6, uso típico 2-3) | Não (parte da PK) | Código da filial | Ordem 1; `padr(ganemp->gFilial,6)` |
| GNOM | CHAR | Sim | Razão social / nome fantasia da filial | `RpsXml()` (consolidado) |
| GCGC | CHAR | Sim | CNPJ da filial | `RpsXml()`; busca por CNPJ em `ganlib1.prg:8284-8288` |
| GINSC_M | CHAR | Sim | Inscrição Municipal | `RpsXml()` |
| GINSC_E | CHAR [INFERÊNCIA] | Sim | Inscrição Estadual | Lista de campos únicos |
| GTIPOLOGR | CHAR | Sim | Tipo de logradouro | `RpsXml()` |
| GLOGR | CHAR | Sim | Logradouro | `RpsXml()` |
| GNUMERO | CHAR | Sim | Número do endereço | `RpsXml()` |
| GCOMPLEM | CHAR [INFERÊNCIA] | Sim | Complemento | Lista de campos únicos |
| GBAIR | CHAR | Sim | Bairro | `RpsXml()` |
| GCID | CHAR | Sim | Descrição do município (texto livre, não FK) | `RpsXml()` — comentário explícito "Descrição município" |
| GEST | CHAR(2) | Sim | UF da filial | `RpsXml()`; usado em `JOIN ... g.gest` |
| GCEP | CHAR | Sim | CEP da filial | `RpsXml()`; `RetornaCodCidadeDNE(ganemp->gcep)` |
| GMUNIBGE | NUMBER [INFERÊNCIA] | Sim | Código IBGE do município da filial | Lista de campos únicos — provável FK `SCADIBGE.CODIGO` |
| GAT | CHAR | Sim | Telefone (atendimento) | `RpsXml()` |
| GTEL | CHAR [INFERÊNCIA] | Sim | Telefone | Lista de campos únicos |
| GFAX | CHAR [INFERÊNCIA] | Sim | Fax | Lista de campos únicos |
| GEMAIL | CHAR | Sim | E-mail da filial | `RpsXml()` |
| GLATITUDE | NUMBER [INFERÊNCIA] | Sim | Latitude (geolocalização da loja) | Lista de campos únicos |
| GLONGITUDE | NUMBER [INFERÊNCIA] | Sim | Longitude | Lista de campos únicos |
| GEAN | CHAR [INFERÊNCIA] | Sim | Código EAN da filial | Lista de campos únicos |
| GTAB | CHAR | Sim | Código de tabela associada (ordem 2) | `ganlib2.prg:85491`, `ganlib4.prg:75619` |
| GFTP | CHAR | Sim | Configuração de FTP para shopping/marketplace | `gan_1.prg:15704,15987` |
| GLIBMOV | CHAR | Sim | Libera movimento (flag de shopping) | `gan_1.prg:15701,15976` |
| GLOG_FLV | CHAR | Sim | Log de checkpoint de processamento (FLV) | `gan_1.prg:15714,15980` |
| GSEPPROUSU | NUMBER | Sim | Tipo de login de baixa/separação (projeto Checkout) | `gan_1.prg:15715,15988` |
| GSEP_PROD | CHAR | Sim | Separação de produto (flag "N"/"S") | `caixa_lib.prg:39488` (comentado) |
| GCREDENC | LOGICAL | Sim | Credenciado (flag) | `gan_1.prg:15700,15975` |
| GCOMISSAOL | NUMBER | Sim | Percentual/valor de comissão de loja (shopping) | `gan_1.prg:15724,16001` |
| GCC_ESTMIN | NUMBER | Sim | Estoque mínimo — Click and Collect | `api-inventorycc.prg:128` |
| GESTMINIMO | NUMBER | Sim | Estoque mínimo geral da filial | `gan_1.prg:15723,16000` |
| GFILAT | CHAR [INFERÊNCIA] | Sim | Filial de atendimento associada (CD?) | `caixa.prg:3943` |
| GFILCD | LOGICAL | Sim | Indica se a filial é um Centro de Distribuição | `gan_1.prg:15694,15969` |
| GFIL_CC | CHAR(1) | Sim | Habilitado para Click and Collect: `"S"`/outro | `api-inventorycc.prg:129` |
| GPFC | NUMBER [INFERÊNCIA] | Sim | Parâmetro numérico de filial (não identificado em detalhe) | `gan_1.prg:15692,15967` |
| GPERC | NUMBER | Sim | Percentual (shopping); default 100 se zero | `gan_1.prg:15707` |
| GPERC_BL | NUMBER | Sim | Percentual de comissionamento BLA do shopping | `gan_1.prg:15710,15802` |
| GPERC_CC | NUMBER | Sim | Percentual — Click and Collect | `gan_1.prg:15719,15994` |
| GVRLB | CHAR/NUMBER [INFERÊNCIA] | Sim | Valor relacionado a "LB" do shopping | `gan_1.prg:15706,15984` |
| GENVIA | CHAR | Sim | Envio de fatura do shopping ("N" default) | `gan_1.prg:15703,15982` |
| GENVIAEST | CHAR | Sim | Envio de estoque ao site | `gan_1.prg:15722,15999` |
| GVALIDACC | LOGICAL | Sim | Validação de baixa Click and Collect | `gan_1.prg:15720,15995` |
| GIMPLASER | CHAR(1) | Sim | Impressora laser habilitada: `"S"` | `caixa.prg:5907`, `caixa_ecf.prg:4163` |
| GIE_CAJ1 | CHAR [INFERÊNCIA] | Sim | Inscrição Estadual — regime "CAJ1" (caixa/filial especial) | `ext_ent_sai.prg:2138` |
| GUID_MFE | CHAR | Sim | GUID do MFE (Módulo Fiscal Eletrônico — SAT) | `caixa_ecf.prg:10392`, `gan_467.prg:8011` |
| GENDER | CHAR | Sim | Endereço (campo genérico, não gênero de pessoa) | `api-billing-printer.prg:161`, `apigan.prg:513` |
| LFIL | CHAR/LOGICAL [INFERÊNCIA] | Sim | Campo comparado a filial em laço (`lfil=ganemp->lfil`), uso incerto | `gan_1.prg:5764` (comentado) |
| GHORAFUNC | CHAR [INFERÊNCIA] | Sim | Horário de funcionamento | Lista de campos únicos |
| GESTAT_uso | (ver GESTMINIMO) | | | |

### Relacionamentos
- `GCOD + GFILIAL` (STR(1)+GFILIAL) — chave usada como FK composta por dezenas de tabelas
  transacionais: `TCREC` (título a receber), `FRSAID` (nota de saída), `EST_DIA`, `FNFSERV`, etc.
- `GEST` → filtra por UF em relatórios (`JOIN ganemp g ON e.efil = g.gfilial ... g.gest`)
- `GMUNIBGE` → `SCADIBGE.CODIGO` [INFERÊNCIA]
- Apenas filiais existentes em `GANEMP` são consideradas "ativas" em diversos filtros (`WHERE mfil IN
  (SELECT GFILIAL FROM ganemp)`)

### Rotinas .prg relevantes
- `gan_1.prg` (trecho ~15690-16001) — tela/rotina de manutenção de parâmetros de shopping/marketplace da filial
- `ganlib3.prg` — geração de RPS/NFSe usa `GANEMP` como dados do prestador de serviço
- `safx_manual.prg` / `safx_manua_15062026l.prg` — extração fiscal por filial/UF com `JOIN ganemp`
- `api-inventorycc.prg` — API de inventário Click and Collect, valida filial habilitada
- `acc_abre_caixa.prg` / `acc_dav_pend_cx.prg` — abertura de caixa por filial

### Observações / Inferências assumidas
- `GCID` é descrito no código como texto livre ("Descrição município"), não uma FK numérica — diferente
  do padrão de `SCADGER.RCID`, que é FK para `SCADCID`.
- Muitos campos de `GANEMP` pertencem a um subconjunto de "parâmetros de shopping/marketplace"
  (GFTP, GLIBMOV, GCOMISSAOL, GPERC*, GENVIA*) concentrados na rotina `gan_1.prg` — sugerindo que
  `GANEMP` também armazena configuração comercial por loja, além dos dados cadastrais fiscais.
- Não foi possível confirmar precisão numérica de `GPERC`, `GPERC_BL`, `GPERC_CC`, `GCOMISSAOL`.

---

## GANSENHA
**Propósito de negócio:** Cadastro de usuários/funcionários com acesso ao sistema GAN — login, senha
(criptografada), nível de acesso, grupo, cargo, vínculo com RH e filial de lotação.
**Prefixo de campos:** `S`.
**Chave de consulta / índice principal:** Ordem padrão (usada sem `DbSetOrder` explícito na maioria
dos `DbSeek`) aparenta ser `SCODIGO` (código/login do usuário) **[INFERÊNCIA]**. Ordens explícitas
confirmadas:
- Ordem 5 → `STR(SCRACHA,6)` (busca por número de crachá)
- Ordem 6 → `PADR(SNOME,30)` (busca por nome, 30 posições)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| SCODIGO | CHAR | Não (provável PK) | Código/login do usuário | `apilg.prg:537,623` |
| SEMP | CHAR(1) | Sim | Empresa do usuário | `apilg.prg:781` (`"1"`) |
| SFILIAL | CHAR | Sim | Filial de lotação | `apilg.prg:790` |
| SNOME | CHAR | Sim | Nome/apelido do usuário | `api-billing-srv.prg:341` |
| SNOMEREAL | CHAR(30 aprox.) | Sim | Nome real completo (ordem 6); contém `"DESLIG"` quando desligado | `api-authentication.prg:488-489` |
| SSENHA | CHAR(20) | Sim | Senha criptografada (`le_cripto`) / `SPACE(20)` para resetar | `apilg.prg:776,861` |
| SGRP | CHAR | Sim | Grupo de acesso (ex.: `"VENDEDOR"`) | `apilg.prg:777` |
| SGER | CHAR | Sim | Origem/gerador do cadastro (ex.: `"APILG"`) | `apilg.prg:867` |
| SNIVEL | CHAR/NUMBER | Sim | Nível de acesso do usuário | `altera_tempvidaped.prg:11` (`val()`) |
| SCARGO | CHAR | Sim | Cargo (texto livre / vindo de integração RH) | `apilg.prg:784`, `agendaext.prg:389` |
| SCARGORH | NUMBER(5) | Sim | Código do cargo no RH — FK `RHCADCARGO.CODCARGO` | `api-pricing.prg:2056,2069` |
| SCRACHA | NUMBER(6) | Sim | Número do crachá (ordem 5) | `apilg.prg:552,786` |
| SDESLIG | LOGICAL | Sim | Usuário desligado | `api-authentication.prg:488` |
| SDTULT | DATE | Sim | Data do último acesso/uso | `apilg.prg:789,865` |
| SDTULTALT | DATE | Sim | Data da última alteração de senha/cadastro | `ger_user_treina.prg:52` |
| SEMAIL | CHAR | Sim | E-mail do usuário | `apilg.prg:787`, `aj_piscofins_monitora.prg:207` |
| SESPEC | CHAR/LOGICAL [INFERÊNCIA] | Sim | Especial/flag adicional (origem SQL de sincronização) | `cpgan.prg:70` |
| SLOGSUG | CHAR/LOGICAL [INFERÊNCIA] | Sim | Login sugerido | `cpgan.prg:81` |
| SNETMAIL | LOGICAL | Sim | Recebe notificações por e-mail interno (net mail) | `caixa_lib.prg:23060` |
| SSAIDASIST | CHAR/LOGICAL [INFERÊNCIA] | Sim | Saída de sistema (log de logout?) | `cpgan.prg:77` |
| STTY | CHAR | Sim | Terminal/TTY de origem do usuário (ex.: `"vn:"+SCODIGO`) | `apilg.prg:862` |

### Relacionamentos
- `SCARGORH` → `RHCADCARGO.CODCARGO`
- `RVEND` de `SCADGER` provavelmente referencia `GANSENHA.SCODIGO` (vendedor) [INFERÊNCIA]
- Usado extensivamente como "usuário logado" em campos de auditoria de outras tabelas (`RUSER`,
  `RUSERCAD`, `TCUSER`, etc. em várias tabelas do sistema)

### Rotinas .prg relevantes
- `apilg.prg` — cadastro/atualização de usuário via API de integração (mapeia quase todos os campos S*)
- `atualiza_gansenha.prg` — sincronização/cópia de campos `GANSENHA` para tabela temporária
- `api-authentication.prg` — validação de login (checa `SDESLIG`, nome)
- `cad_func_rm.prg` / `cad_func_rm.prg` (via RH) — integração de funcionários
- `agendaext.prg` — exibe nome/cargo do usuário solicitante

### Observações / Inferências assumidas
- Não foi encontrado `DbSetOrder` explícito para a busca mais comum (por `SCODIGO`); assume-se que é a
  ordem padrão (1) da tabela, mas isso não foi confirmado por evidência direta de índice.
- `SESPEC`, `SLOGSUG`, `SSAIDASIST` aparecem apenas em cópias de campo (`TMP->CAMPO := GANSENHA->CAMPO`)
  sem contexto de negócio explícito — significado exato incerto.

---

## SCADCID
**Propósito de negócio:** Cadastro de cidades brasileiras, com alíquotas fiscais municipais (ISS,
ICMS) e código IBGE — usado para cálculo de tributos e localização de clientes/filiais.
**Prefixo de campos:** `D`.
**Chave de consulta / índice principal:** Ordem 1 → `STR(DCOD,6)` (código numérico da cidade, 6
dígitos). Existe uma ordem 2 (`cad_scaddne.prg:198`, contexto de correção de CEP — provavelmente por
`DUF`+`DCID` ou similar) **[INFERÊNCIA]** sem seek explícito capturado.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DCOD | NUMBER(6) | Não (PK, ordem 1) | Código interno da cidade | `Str(nCodCid,6)`, `Str(scadger->rcid,6)` |
| DCID | CHAR | Sim | Nome/descrição da cidade | `RpsXml()` — `aTom[8] := scadcid->DCID` |
| DCID2 | CHAR [INFERÊNCIA] | Sim | Nome alternativo/normalizado da cidade | Lista de campos únicos |
| DNOME | CHAR [INFERÊNCIA] | Sim | Nome (possível duplicidade com DCID) | Lista de campos únicos |
| DUF | CHAR(2) | Sim | UF da cidade | `ascan(aEstados, {|a| a[2]=scadcid->duf})` |
| DCEP | CHAR [INFERÊNCIA] | Sim | CEP-base da cidade | Lista de campos únicos |
| DIBGE | NUMBER (7 dígitos, padrão IBGE) | Sim | Código IBGE do município — FK `SCADIBGE.CODIGO` | `RpsXml()`, `Nfe_Servico` (CMUNFG) |
| DCODROD | CHAR/NUMBER [INFERÊNCIA] | Sim | Código rodoviário/logístico da cidade | Lista de campos únicos |
| DAREA | CHAR/NUMBER [INFERÊNCIA] | Sim | Área/região logística | Lista de campos únicos |
| DREGIAO | CHAR [INFERÊNCIA] | Sim | Região (ex.: Sudeste, Sul) | Lista de campos únicos |
| DTRANSP | CHAR [INFERÊNCIA] | Sim | Transportadora padrão da cidade (FK textual `SCADGER.RCOD`) | Lista de campos únicos |
| DNIO24H | CHAR/LOGICAL [INFERÊNCIA] | Sim | Entrega em 24h disponível | Lista de campos únicos |
| DAL_ICM | NUMBER(percentual) | Sim | Alíquota de ICMS do município/UF | Lista de campos únicos |
| DAL_ISS | NUMBER(percentual) | Sim | Alíquota de ISS do município | Lista de campos únicos |

### Relacionamentos
- `DCOD` ← `SCADGER.RCID`, `SCADGER.RCIDCB`, `SCADGER.RCIDET`, `SCADGERE.RECIDET`, `SCADDNE.DCOD` (via ordem 5)
- `DIBGE` → `SCADIBGE.CODIGO`
- `DUF` usado para filtro de estados excluídos em extrações de base de clientes (`extdados.prg`)

### Rotinas .prg relevantes
- `ajusta_nfe_tz.prg` — usa `SCADCID` para montar dados de tomador/prestador de RPS/NFSe
- `RpsXml()` em `ganlib3.prg` — geração de XML de NFSe (endereço IBGE do tomador)
- `extdados.prg` — filtro de extração de clientes por cidade/estado
- `acertacep.prg` — correção de faixa de CEP, relaciona `SCADDNE` a `SCADCID`
- `agendaext.prg` — validação de cidade em cadastro de agenda externa

### Observações / Inferências assumidas
- Campo `DCID2`/`DNOME` podem ser redundantes (nome normalizado sem acento vs. nome com acento) —
  não foi possível confirmar diferença exata pelo uso encontrado.
- Alíquotas `DAL_ICM`/`DAL_ISS` inferidas apenas pelo nome do campo (não houve leitura direta capturada
  no grep, apenas presença na lista de campos únicos).

---

## SCADIBGE
**Propósito de negócio:** Tabela auxiliar de códigos IBGE de município, usada para preencher o campo
`cMunFG` (código de município de geração) exigido pelo layout da NF-e/NFSe da SEFAZ.
**Prefixo de campos:** nenhum prefixo de tabela (campos genéricos `CODIGO`, `NOME`, `UF`).
**Chave de consulta / índice principal:** Ordem 1 → `DbSeek(SCADCID->DIBGE)` — chave é o próprio
código IBGE.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CODIGO | NUMBER (7 dígitos, padrão IBGE) | Não (PK, ordem 1) | Código IBGE do município | `ganlib3.prg:21059-21594`, `ajusta_nfe_tz.prg:250-428` |
| NOME | CHAR [INFERÊNCIA] | Sim | Nome do município | Lista de campos únicos |
| UF | CHAR(2) [INFERÊNCIA] | Sim | UF do município | Lista de campos únicos |

### Relacionamentos
- `CODIGO` ← `SCADCID.DIBGE`, `GANEMP.GMUNIBGE` [INFERÊNCIA]
- Usado diretamente na tag `cMunFG` do XML de NFe/NFSe (grupo de identificação fiscal)

### Rotinas .prg relevantes
- `ganlib3.prg` (linhas ~21059-24623) — múltiplos pontos de geração de NFe/NFSe fazem `DbSeek(SCADCID->DIBGE)`
- `ajusta_nfe_tz.prg` — ajuste de timezone de nota usa código IBGE do tomador e do prestador

### Observações / Inferências assumidas
- Tabela pequena, praticamente somente-leitura (não foi encontrada rotina de manutenção/cadastro
  dedicada nos 15 arquivos que a referenciam — provavelmente carregada por script de carga em lote,
  fora do escopo dos `.prg` da raiz).

---

## SCADDNE
**Propósito de negócio:** Base DNE (Diretório Nacional de Endereços) dos Correios — associa CEP a
logradouro, bairro, complemento e cidade, usada para completar/corrigir endereços de clientes
automaticamente a partir do CEP.
**Prefixo de campos:** nenhum prefixo consistente (campos com nome direto: `CEP`, `BAIRRO`, `CIDADE`,
`ESTADO`, `LOGRAD`, `COMPLEM`, `TIPO_LOGR`, `DCOD`).
**Chave de consulta / índice principal:**
- Ordem 1 → `CEP` (busca direta por CEP)
- Ordem 3 → existe, contexto de manutenção (`cad_scaddne.prg:217`) [INFERÊNCIA — chave não capturada]
- Ordem 5 → `STR(DCOD,6)` — busca por código de cidade (`SCADGER->RCID`), compatível com `SCADCID.DCOD`

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CEP | CHAR(8) | Não (PK, ordem 1) | CEP (sem hífen) | `DbSeek(StrTran(cCEP,"-",""))` em `dne_excecao.prg`, `cor_cepped.prg` |
| TIPO_LOGR | CHAR | Sim | Tipo de logradouro | Lista de campos únicos |
| LOGRAD | CHAR | Sim | Logradouro | Lista de campos únicos |
| COMPLEM | CHAR | Sim | Complemento | Lista de campos únicos |
| BAIRRO | CHAR | Sim | Bairro | Lista de campos únicos |
| CIDADE | CHAR | Sim | Nome da cidade (texto) | Lista de campos únicos |
| ESTADO | CHAR(2) | Sim | UF | Lista de campos únicos |
| DCOD | NUMBER(6) | Sim | Código da cidade — FK `SCADCID.DCOD` (ordem 5) | `funcoesmastersaf.prg:1908` |
| SR_RECNO | NUMBER [INFERÊNCIA] | Sim | Provável campo técnico de controle (RecNo espelhado) | Lista de campos únicos |

### Relacionamentos
- `DCOD` → `SCADCID.DCOD`
- `CEP` usado para localizar/validar `SCADGER.RCEP` e `GANEMP.GCEP`

### Rotinas .prg relevantes
- `cad_scaddne.prg` — manutenção/cadastro da base DNE (múltiplas ordens de índice)
- `acertacep.prg` — corrige faixa de CEP, cruza `SCADDNE` com `SCADCID`
- `cor_cepped.prg` — correção de CEP em pedido
- `dne_excecao.prg` — tratamento de exceções de CEP não encontrado
- `apilg.prg` — busca de endereço por CEP (`req["senderRegistryRequest"]["ZipCode"]`) em integração
- `gan_lei.prg` — leitura/carga de faixa de CEP (`Dbseek(aResultSet[icount,3], .T.)`, soft seek)

### Observações / Inferências assumidas
- **Migração em andamento para Oracle**: o código verifica `IsTableOracle("scaddne")` antes de decidir
  o fluxo de acesso (`acertacep.prg`), indicando que, no momento da última alteração observada, esta
  tabela estava sendo migrada de DBF local para Oracle — pode já estar 100% em Oracle em produção atual.
- Índice de ordem 3 mencionado no código (`cad_scaddne.prg:217`) sem chave capturada por grep — necessita
  leitura adicional do arquivo para confirmação se aprofundamento futuro for necessário.

---

## SCADGERE
**Propósito de negócio:** Endereços de entrega alternativos do cliente — permite cadastrar múltiplos
endereços de entrega por cliente (ex.: entrega em endereço diferente do cadastro principal), cada um
identificado por cliente + sequência.
**Prefixo de campos:** `RE`.
**Chave de consulta / índice principal:** Ordem 1 → `RECOD + STR(RESEQPERF,3)` (código do cliente +
sequência do endereço, 3 dígitos).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RECOD | CHAR | Não (parte da PK) | Código do cliente — FK `SCADGER.RCOD` | `DbSeek(fcarped->ccodcli+str(fcarped->cseq,3))` |
| RESEQPERF | NUMBER(3) | Não (parte da PK) | Sequência do endereço para este cliente | Ordem 1, `Str(...,3)` |
| RECLIFILPJ | CHAR [INFERÊNCIA] | Sim | Filial do cliente PJ (multi-loja/multi-CNPJ) | Lista de campos únicos |
| RETIPOLOGR | CHAR | Sim | Tipo de logradouro | Lista de campos únicos |
| RELOGR | CHAR | Sim | Logradouro | Lista de campos únicos |
| RENUMERO | CHAR | Sim | Número | Lista de campos únicos |
| RECOMPLEM | CHAR | Sim | Complemento | Lista de campos únicos |
| REBAIRET | CHAR | Sim | Bairro (endereço de entrega) | Lista de campos únicos |
| RECEPET | CHAR | Sim | CEP (endereço de entrega) | `api-printer.prg:313` |
| RECIDET | NUMBER | Sim | Cidade (endereço de entrega) — FK `SCADCID.DCOD` | `caixa.prg:5898` (`scadcid->(dbseek(str(scadgere->recidet,6)))`) |
| RECODE | CHAR [INFERÊNCIA] | Sim | Código auxiliar (não identificado com precisão) | Lista de campos únicos |
| REENDET | CHAR [INFERÊNCIA] | Sim | Endereço de entrega (texto consolidado) | Lista de campos únicos |
| REGUIA | CHAR/NUMBER [INFERÊNCIA] | Sim | Guia associada ao endereço (logística) | Lista de campos únicos |
| REPREF | CHAR [INFERÊNCIA] | Sim | Ponto de referência | Lista de campos únicos |
| REOCULTA | LOGICAL [INFERÊNCIA] | Sim | Endereço oculto/inativo | Lista de campos únicos |
| RESPRECEB | CHAR [INFERÊNCIA] | Sim | Responsável pelo recebimento | Lista de campos únicos |
| RTIPIMOVEL | CHAR [INFERÊNCIA] | Sim | Tipo de imóvel deste endereço | Lista de campos únicos |
| LATITUDE | NUMBER [INFERÊNCIA] | Sim | Latitude do endereço de entrega | Lista de campos únicos |
| LONGITUDE | NUMBER [INFERÊNCIA] | Sim | Longitude do endereço de entrega | Lista de campos únicos |

### Relacionamentos
- `RECOD` → `SCADGER.RCOD`
- `RECIDET` → `SCADCID.DCOD`
- Usada por `FCARPED` (pedido) via `CCODCLI + STR(CSEQ,3)` para validar horário de corte de entrega
  (`caixa_lib.prg`, "Validar horario de corte")

### Rotinas .prg relevantes
- `caixa.prg` / `caixa_lib.prg` — valida horário de corte de entrega no PDV/pedido usando endereço do cliente
- `cor_cepped.prg` — correção de CEP de endereço de entrega
- `corretor_nfe.prg` — corretor de dados de NF-e usa endereço de entrega
- `exporta_venda_futura.prg` / `emite_rem_ant.prg` — exportação/emissão usando endereço de entrega
- `ajusta_nfe_tz.prg` — ajuste de nota usa `SCADGERE` junto com `SCADGER`/`SCADCID`
- `acertacep.prg` — correção de CEP em massa (nota: em migração para Oracle, ver `IsTableOracle`)

### Observações / Inferências assumidas
- Também em processo de migração para Oracle (`IsTableOracle("scadgere")` em `acertacep.prg`).
- Vários campos (RECODE, REGUIA, RESPRECEB) aparecem apenas na lista de campos únicos, sem contexto
  de leitura/escrita capturado — significado inferido apenas pelo nome.

---

## SCADGERC
**Propósito de negócio:** Complemento de cadastro do cliente/fornecedor — principalmente e-mails de
contato (até 5 endereços) e dados de comissão/bloqueio adicionais, separados da tabela principal
`SCADGER`.
**Prefixo de campos:** `E`.
**Chave de consulta / índice principal:** Ordem 1 → `ECOD` (código do cliente/fornecedor, mesmo valor
de `SCADGER.RCOD`) — confirmado por comentário no código (`gan_23f.prg:37427`: "order(1) => ECOD").

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ECOD | CHAR | Não (PK, ordem 1) | Código do cliente/fornecedor — FK `SCADGER.RCOD` | `DbSeek(scadger->rcod)` em dezenas de pontos |
| EEMAIL | CHAR | Sim | E-mail principal | `RpsXml()`, `extdados.prg` |
| EEMAIL2 | CHAR | Sim | E-mail secundário | `extdados.prg:456-1469` |
| EEMAIL3 | CHAR [INFERÊNCIA] | Sim | E-mail adicional | Lista de campos únicos |
| EEMAIL4 | CHAR [INFERÊNCIA] | Sim | E-mail adicional | Lista de campos únicos |
| EEMAIL5 | CHAR [INFERÊNCIA] | Sim | E-mail adicional | Lista de campos únicos |
| EFDTBLOQ | DATE [INFERÊNCIA] | Sim | Data de bloqueio financeiro | Lista de campos únicos |
| EFUBLOQ | CHAR [INFERÊNCIA] | Sim | Usuário que bloqueou | Lista de campos únicos |
| EVCOMIS | NUMBER (percentual) [INFERÊNCIA] | Sim | Percentual de comissão associada ao cliente/representante | Lista de campos únicos |
| EVEN_EX | CHAR/NUMBER [INFERÊNCIA] | Sim | Não identificado com precisão | Lista de campos únicos |

### Relacionamentos
- `ECOD` → `SCADGER.RCOD` (relação 1:1, complemento de cadastro)

### Rotinas .prg relevantes
- `extdados.prg` — extração de base de e-mail marketing, valida existência de e-mail em `SCADGERC` para
  clientes PF e PJ, com regras diferentes por tipo de pessoa
- `RpsXml()` em `ganlib3.prg` — usa `EEMAIL` como e-mail do tomador na NFSe quando não há e-mail de integração
- `api-fastprime.prg` — retorna e-mail do cliente via `SCADGERC->EEMAIL`
- `corretor_nfe.prg` — corretor de NF-e consulta e-mail complementar do cliente
- `extrai_lcganhou.prg` — extração de lista de casamento usa `SCADGERC`

### Observações / Inferências assumidas
- A regra de negócio em `extdados.prg` só considera o cliente "com e-mail válido" se **ambos**
  `EEMAIL` e `EEMAIL2` não estiverem vazios simultaneamente (`empty(eemail) .and. empty(eemail2)` →
  descarta), ou seja, basta um dos dois campos preenchido.

---

## ECADMOV
**Propósito de negócio:** Cadastro de tipos de movimento (documento) — define, para cada código de
tipo de documento fiscal/estoque (`TCOD`, ex.: `VM`=Venda Mercadoria, `TR`, `DV`, `KE`), a descrição
e se o movimento afeta o saldo de estoque (`TC_EST`), além de parâmetros contábeis, fiscais e de
comissão associados ao tipo de movimento.
**Prefixo de campos:** `T`.
**Chave de consulta / índice principal:** Ordem 1 → `TCOD` (código do tipo de movimento).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TCOD | CHAR(2) | Não (PK, ordem 1) | Código do tipo de movimento (ex.: `VM`, `TR`, `DV`, `KE`) | `DbSeek(cTipoMov)`, uso massivo |
| TDESC | CHAR | Sim | Descrição do tipo de movimento | `gan_467.prg:51642` |
| TC_EST | NUMBER(1) (0/1) | Sim | Controla se o movimento afeta estoque — valores e semântica **inconsistentes entre análises legadas** (ver observações) | Consolidado — múltiplas fontes conflitantes |
| TBLOQ | CHAR/LOGICAL [INFERÊNCIA] | Sim | Movimento bloqueado | Lista de campos únicos |
| TC_COMP | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag de composição (item de composição) | Lista de campos únicos |
| TC_CPG | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag de condição de pagamento associada | Lista de campos únicos |
| TC_QTE | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag/controle de quantidade | Lista de campos únicos |
| TC_TER | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag "terceiro" (movimento de terceiro) | Lista de campos únicos |
| TC_VEN | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag de venda | Lista de campos únicos |
| TC_VR | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag de valor | Lista de campos únicos |
| TCCRED | NUMBER/CHAR [INFERÊNCIA] | Sim | Conta contábil de crédito associada | Lista de campos únicos |
| TCDEB | NUMBER/CHAR [INFERÊNCIA] | Sim | Conta contábil de débito associada | Lista de campos únicos |
| TCHIST | CHAR [INFERÊNCIA] | Sim | Histórico contábil padrão | Lista de campos únicos |
| TCICM | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota/flag de ICMS associada ao movimento | Lista de campos únicos |
| TCIPI | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota/flag de IPI associada | Lista de campos únicos |
| TCODDV | CHAR [INFERÊNCIA] | Sim | Código de movimento de devolução associado | Lista de campos únicos |
| TCONFINS | NUMBER (percentual) [INFERÊNCIA] | Sim | Flag/alíquota de COFINS | Lista de campos únicos |
| TCREDIT | NUMBER/CHAR [INFERÊNCIA] | Sim | (possível duplicidade com TCCRED) | Lista de campos únicos |
| TCUST | NUMBER/CHAR [INFERÊNCIA] | Sim | Flag de atualização de custo | Lista de campos únicos |
| TDEBIT | NUMBER/CHAR [INFERÊNCIA] | Sim | (possível duplicidade com TCDEB) | Lista de campos únicos |
| TDESTAQIPI | CHAR/LOGICAL [INFERÊNCIA] | Sim | Destaca IPI na nota | Lista de campos únicos |
| TDEVCLI | CHAR/LOGICAL [INFERÊNCIA] | Sim | Movimento é devolução de cliente | Lista de campos únicos |
| TDICM | NUMBER [INFERÊNCIA] | Sim | Diferencial de ICMS associado | Lista de campos únicos |
| TDIPI | NUMBER [INFERÊNCIA] | Sim | Diferencial de IPI associado | Lista de campos únicos |
| TEDI | CHAR/LOGICAL [INFERÊNCIA] | Sim | Movimento originado de EDI | Lista de campos únicos |
| TEDIVF | CHAR/LOGICAL [INFERÊNCIA] | Sim | EDI de venda futura | Lista de campos únicos |
| TCAJAMAR1 | CHAR/NUMBER [INFERÊNCIA] | Sim | Parâmetro específico "Cajamar 1" (CD) | Lista de campos únicos |
| TCAJAMAR2 | CHAR/NUMBER [INFERÊNCIA] | Sim | Parâmetro específico "Cajamar 2" (CD) | Lista de campos únicos |
| TEXCL_CAJ1 | CHAR/LOGICAL [INFERÊNCIA] | Sim | Exclusão do CD Cajamar 1 | Lista de campos únicos |
| TFTER | CHAR/NUMBER [INFERÊNCIA] | Sim | Flag terceiro (variante) | Lista de campos únicos |
| TFUNC | CHAR(1) [INFERÊNCIA] | Sim | Função do movimento (E=Entrada, S=Saída, análogo a `EMOVIMTO.MFUNC`) | Padrão observado em `EMOVIMTO` |
| THICM | NUMBER [INFERÊNCIA] | Sim | Histórico/flag de ICMS (variante) | Lista de campos únicos |
| THIPI | NUMBER [INFERÊNCIA] | Sim | Histórico/flag de IPI (variante) | Lista de campos únicos |
| THIST | CHAR [INFERÊNCIA] | Sim | Histórico (variante de TCHIST) | Lista de campos únicos |
| TNATOPMSAF | CHAR [INFERÊNCIA] | Sim | Natureza de operação para SAF/fiscal | Lista de campos únicos |
| TNOPS | CHAR [INFERÊNCIA] | Sim | Natureza de operação padrão | Lista de campos únicos |
| TREF | CHAR [INFERÊNCIA] | Sim | Referência (movimento relacionado) | Lista de campos únicos |
| TSOMAIPI | CHAR/LOGICAL [INFERÊNCIA] | Sim | Soma IPI na base | Lista de campos únicos |
| SR_RECNO | NUMBER [INFERÊNCIA] | Sim | Campo técnico de controle | Lista de campos únicos |

### Relacionamentos
- `TCOD` ← `ERENT.TTIPDOC` (`ERENT->ttipdoc := ECADMOV->TCOD`), `FNFSERV.FTIPDOC` (via `FRSERV`),
  `EMOVIMTO.MMOV`, `CONHEC` (indiretamente via tipo de documento de frete)

### Rotinas .prg relevantes
- `fiscal_codajuste.prg` — ajuste de código fiscal usa `TCOD`
- `ftabela_param_frete_st.prg` — parâmetros de frete/ST por tipo de movimento
- `gan_467.prg` — múltiplos pontos de emissão/consulta fiscal usam `ECADMOV` para descrição do tipo de doc.
- `bi_exporta_estoque.prg` — exportação de estoque para BI cruza `EMOVIMTO.MMOV` com `ECADMOV.TCOD`
- `api-posa.prg` — busca tipo de movimento `"KE"` (provável ajuste/baixa específica de POS)

### Observações / Inferências assumidas
- **Conflito de documentação sobre `TC_EST`**: o consolidado de análises legadas registra duas
  interpretações diferentes em documentos distintos — um diz "TC_EST: Controla estoque (0=Sim, 1=Não)"
  e outro aponta que o filtro `tc_est = 0` estava **excluindo** quase todos os movimentos que deveriam
  afetar estoque, sugerindo que na prática **`TC_EST = 1` é que indica "afeta estoque"** (o filtro
  correto identificado na correção foi trocar para `tc_est = 1` ou remover o filtro). **Antes de usar
  este campo em qualquer regra de negócio, validar o valor real em produção** — não confiar apenas no
  nome/comentário do campo.
- A maior parte dos campos de `ECADMOV` (parâmetros contábeis/fiscais por tipo de movimento) foi
  identificada apenas pela lista de campos únicos, sem contexto de leitura capturado — significado
  inferido pelo nome, seguindo o padrão de outros campos já confirmados na mesma tabela.

---

## ECADREP
**Propósito de negócio:** Percentual de "representatividade"/rateio de custo de um produto por UF
(e opcionalmente por filial), usado no cálculo de ICMS-ST e custo por filial (substitutivo tributário
regionalizado).
**Prefixo de campos:** `R`.
**Chave de consulta / índice principal:** Ordem 1 → `RCOD(produto) + RUF + RFIL` (produto + UF +
filial; busca com filial em branco como fallback quando não há registro específico por filial —
"RFS37004 - Custo por Filial").

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RCOD | CHAR | Não (parte da PK) | Código do produto — FK `ECADMAT` [INFERÊNCIA] | `DbSeek(cProduto+cEstado+cFilial)` |
| RUF | CHAR(2) | Não (parte da PK) | UF de referência | Ordem 1 |
| RFIL | CHAR | Sim (parte da PK, pode ser vazio) | Filial (opcional — fallback para "LJ" ou vazio) | `ganlib5.prg:17692-17698` |
| RREP | NUMBER (percentual) [INFERÊNCIA] | Sim | Percentual de representatividade padrão | Lista de campos únicos |
| RREP_AVP | NUMBER (percentual) [INFERÊNCIA] | Sim | Percentual de representatividade — "AVP" (variante) | Lista de campos únicos |
| RREPJUR | NUMBER (percentual) [INFERÊNCIA] | Sim | Percentual de representatividade jurídica | Lista de campos únicos |
| RCR_BNF | NUMBER [INFERÊNCIA] | Sim | Custo/rateio "BNF" | `gan_23f.prg:6295` |
| RCRAVP_BNF | NUMBER [INFERÊNCIA] | Sim | Custo/rateio "AVP BNF" | `rpreco.prg:3804-3805` |
| RCRJUR_BNF | NUMBER [INFERÊNCIA] | Sim | Custo/rateio jurídico "BNF" | `rpreco.prg:3804-3805` |
| RULTCP | DATE/NUMBER [INFERÊNCIA] | Sim | Data/valor da última atualização de custo/preço | Lista de campos únicos |
| RULTCPDT | DATE [INFERÊNCIA] | Sim | Data da última atualização (variante de RULTCP) | Lista de campos únicos |
| RULTCPVP | NUMBER [INFERÊNCIA] | Sim | Último valor de custo/preço "VP" | Lista de campos únicos |

### Relacionamentos
- `RCOD` → `ECADMAT` (cadastro de produtos) [INFERÊNCIA]
- `RUF` → `SCADCID.DUF` / lista de UFs
- `RFIL` → `GANEMP.GFILIAL`

### Rotinas .prg relevantes
- `ganlib5.prg` — cálculo de custo/preço por produto+UF+filial (`nOrderRep`, múltiplos fallbacks de busca)
- `rpreco.prg` / `rpreco_simpl.prg` — atualização de preço usa campos `RCRJUR_BNF`/`RCRAVP_BNF`
- `rcusto_simpl.prg` — cálculo de custo simplificado percorre `ECADREP`
- `gan_23f.prg` — cálculo de custo por filial (projeto "RFS37004 - Custo por Filial")

### Observações / Inferências assumidas
- A maioria dos campos de percentual/valor não teve contexto de atribuição capturado — nomes sugerem
  fortemente "representatividade"/"custo" por UF, mas a fórmula de cálculo exata não foi confirmada
  nesta rodada (ficaria a cargo do domínio de Preços/Frete, documento 10).

---

## ECADECF
**Propósito de negócio:** Cadastro de equipamentos fiscais (ECF — Emissor de Cupom Fiscal / impressora
fiscal) vinculados a cada filial e ponto de venda (PDV/caixa), incluindo número de série, modelo,
contadores fiscais (COO, CRO) e dados de redução Z.
**Prefixo de campos:** `E`.
**Chave de consulta / índice principal:**
- Ordem 2 → `ENUMSERIE` (busca direta por número de série do equipamento)
- Ordem 3 → `STR(EEMP,1) + EFIL + ENUMSERIE` (empresa + filial + série)
- `DBSEEK(STR(nEmp,1) + cFilial + STR(nIp,3))` sugere existência de mais uma ordem por
  empresa+filial+número de PDV (IP) **[INFERÊNCIA — ordem não capturada explicitamente]**

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EEMP | NUMBER(1) | Não (parte da PK) | Código da empresa | `Str(eredzecf->EEMP,1)` |
| EFIL | CHAR | Não (parte da PK) | Filial | `eredzecf->EFIL` |
| ENUMSERIE | CHAR | Não (parte da PK, ordem 2/3) | Número de série do equipamento fiscal | `DbSeek(cSerial)` |
| MODELO_ECF | CHAR [INFERÊNCIA] | Sim | Modelo do equipamento | Lista de campos únicos |
| EMARCA_ECF | CHAR [INFERÊNCIA] | Sim | Marca/fabricante do equipamento | Lista de campos únicos |
| ETIPO_ECF | CHAR [INFERÊNCIA] | Sim | Tipo de equipamento (ECF, SAT, etc.) | Lista de campos únicos |
| ECODEQUIP | CHAR/NUMBER [INFERÊNCIA] | Sim | Código interno do equipamento | Lista de campos únicos |
| ESTATUS | CHAR [INFERÊNCIA] | Sim | Status do equipamento | Lista de campos únicos |
| ENUM_COO | NUMBER [INFERÊNCIA] | Sim | Contador de Ordem de Operação (COO) | Lista de campos únicos |
| ENUM_CRO | NUMBER [INFERÊNCIA] | Sim | Contador de Reinício de Operação (CRO) | Lista de campos únicos |
| ENUM_USU | CHAR/NUMBER [INFERÊNCIA] | Sim | Número de usuário do equipamento | Lista de campos únicos |
| EREDZ_AUTO | LOGICAL [INFERÊNCIA] | Sim | Redução Z automática habilitada | Lista de campos únicos |
| EVR_GT_TOT | NUMBER (precisão não confirmada) [INFERÊNCIA] | Sim | Valor do Grande Total (GT) da última leitura | Lista de campos únicos |
| EDTFLAG_RZ | DATE [INFERÊNCIA] | Sim | Data da última flag de redução Z | Lista de campos únicos |
| EHRFLAG_RZ | CHAR [INFERÊNCIA] | Sim | Hora da última flag de redução Z | Lista de campos únicos |
| EDT_GRA_SB | DATE [INFERÊNCIA] | Sim | Data de gravação de "SB" (não identificado com precisão) | Lista de campos únicos |
| EHR_GRA_SB | CHAR [INFERÊNCIA] | Sim | Hora de gravação de "SB" | Lista de campos únicos |
| EDSC_VR_SB | CHAR [INFERÊNCIA] | Sim | Descrição/valor "SB" | Lista de campos únicos |
| EDSCLINHA1 | CHAR [INFERÊNCIA] | Sim | Texto de cabeçalho/linha 1 do cupom | Lista de campos únicos |
| EDATA_CAD | DATE [INFERÊNCIA] | Sim | Data de cadastro do equipamento | Lista de campos únicos |
| EHORA_CAD | CHAR [INFERÊNCIA] | Sim | Hora de cadastro | Lista de campos únicos |
| EDT_CAD_US | CHAR [INFERÊNCIA] | Sim | Usuário que cadastrou | Lista de campos únicos |
| EHR_CAD_US | CHAR [INFERÊNCIA] | Sim | (variante/duplicidade — hora do usuário de cadastro) | Lista de campos únicos |
| EDATA_REF | DATE [INFERÊNCIA] | Sim | Data de referência | Lista de campos únicos |
| EHORA_REF | CHAR [INFERÊNCIA] | Sim | Hora de referência | Lista de campos únicos |
| EHR_VERAO | LOGICAL [INFERÊNCIA] | Sim | Horário de verão ativo (relacionado a `RetDtHrVerao`) | Lista de campos únicos |
| EIP | CHAR/NUMBER [INFERÊNCIA] | Sim | Número/identificação do PDV (ponto de venda) | `caixa_ecf.prg` (`str(nIp,3)`) |
| EUSER | CHAR [INFERÊNCIA] | Sim | Usuário responsável | Lista de campos únicos |
| EVER_APLIC | CHAR [INFERÊNCIA] | Sim | Versão da aplicação/firmware | Lista de campos únicos |
| EVER_BIBLI | CHAR [INFERÊNCIA] | Sim | Versão da biblioteca de integração ECF | Lista de campos únicos |
| EALIQUOTAS | CHAR/MEMO [INFERÊNCIA] | Sim | Tabela de alíquotas gravada no equipamento | Lista de campos únicos |

### Relacionamentos
- `EEMP + EFIL` → `GANEMP.GCOD + GANEMP.GFILIAL`
- `ENUMSERIE` relaciona-se ao PDV físico usado nas rotinas de caixa (`caixa_ecf.prg`)

### Rotinas .prg relevantes
- `caixa_ecf.prg` — abertura de caixa/PDV, localiza equipamento fiscal por série/empresa+filial+PDV
- `safx_manual.prg` / `safx_manua_15062026l.prg` — extração fiscal SAFX usa `ECADECF` para validar
  redução Z (`EREDZECF`)
- `monitornfp.prg` / `nfp_ecf.prg` — monitoramento de nota fiscal paulista por equipamento
- `sintegra.prg` — geração de arquivo SINTEGRA usa dados do ECF da filial

### Observações / Inferências assumidas
- A grande maioria dos campos foi identificada apenas pela lista de campos únicos (sem contexto de
  leitura/escrita capturado) — nomes são fortemente sugestivos de campos padrão de equipamento fiscal
  brasileiro (COO, CRO, GT, redução Z), mas o significado exato de sufixos como `_SB` não foi confirmado.

---

## ECADNCM
**Propósito de negócio:** Tabela de mapeamento entre código de produto interno (GAN) e código NCM
(Nomenclatura Comum do Mercosul), com alíquotas de importação nacional, usada na emissão fiscal de
NF-e (grupo de imposto de importação/tributação de produto).
**Prefixo de campos:** nenhum prefixo único de tabela (campos: `CODGAN`, `CODNCM`, `ALIQ_IMP`,
`ALIQ_NAC`, `DATANCM`).
**Chave de consulta / índice principal:**
- Ordem 1 → `CODGAN` (código do produto GAN) — usado em `DbSeek(cProduto)`/`DbSeek(hNfe_Itens:cProd)`
- Ordem 2 → `CODNCM` (código NCM) — usado em `DBSETORDER(2), DBSEEK(cNCM)`

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CODGAN | CHAR | Não (PK, ordem 1) | Código do produto no GAN — FK `ECADMAT` | `DbSeek(hNfe_Itens:cProd)`, `rot_medmovel.prg` |
| CODNCM | CHAR(8, padrão NCM) | Sim (ordem 2) | Código NCM do produto | `rot_medmovel.prg:187` |
| ALIQ_IMP | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota de imposto de importação | Lista de campos únicos |
| ALIQ_NAC | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota nacional (produto nacional) | Lista de campos únicos |
| DATANCM | DATE [INFERÊNCIA] | Sim | Data de vigência do código NCM | Lista de campos únicos |

### Relacionamentos
- `CODGAN` → `ECADMAT` (cadastro de produtos) [INFERÊNCIA — ver domínio 5]
- Usado diretamente na geração do campo `NCM` do XML de NF-e (grupo I05)

### Rotinas .prg relevantes
- `ganlib3.prg` — geração de itens de NF-e/NFSe consulta `ECADNCM` por código de produto
- `ajusta_nfe_tz.prg` — ajuste de nota busca NCM do item
- `cad_exc_cst60.prg` — cadastro de exceção de CST 60 (substituição tributária) usa ordem 2 (NCM)
- `rot_medmovel.prg` — rotina de "média móvel"(?) busca por SKU e por NCM
- `extracao_robo.prg` — robô de extração fiscal consulta NCM por produto

### Observações / Inferências assumidas
- No layout de XML mapeado no consolidado, o campo `NCM` do item de NFSe aparece como fixo `"00"` em
  vez de vir de `ECADNCM` — ou seja, `ECADNCM` parece ser usado primariamente para **NF-e de produto**
  (modelo 55) e não para NFSe pura de serviço.

---

## CHAMADOCRM
**Propósito de negócio:** Registro de chamados/ocorrências de atendimento ao cliente (CRM/SAC)
vinculados a um cliente, produto, pedido e/ou nota fiscal — usado para rastrear reclamações, trocas
solicitadas e follow-up de atendimento, com integração externa a um sistema de CRM (campo de
`IsTableOracle` sugere migração de origem Oracle específica ou consolidação).
**Prefixo de campos:** nenhum prefixo único (campos com nome direto).
**Chave de consulta / índice principal:**
- Ordem 1 → `FILPED + STR(PEDIDO,7) + TABELA` (filial do pedido + pedido + tabela)
- Ordem 3 → `STR(NROCHAMADO,10) + STR(NROITEM,10)` (número do chamado + item)
- Ordem 4 → `SITUACAO + DTOS(DTCHAMADO)` (situação + data do chamado, permite busca parcial por
  situação+ano+mês via `OrdScope`)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NROCHAMADO | NUMBER(10) | Não (parte da PK, ordem 3) | Número do chamado no CRM | `Str(nNroChamado,10)` |
| NROITEM | NUMBER(10) | Não (parte da PK, ordem 3) | Número do item dentro do chamado | `Str(nNroItem,10)` |
| DTCHAMADO | DATE | Não (parte da chave de ordem 4) | Data de abertura do chamado | `ganlib1.prg:50555`, `ganlib2.prg:85389` |
| HRCHAMADO | CHAR [INFERÊNCIA] | Sim | Hora de abertura do chamado | Lista de campos únicos |
| SITUACAO | CHAR(1) | Não (parte da chave de ordem 4) | Situação do chamado: `"P"`=Pendente/Processando, `"R"`=Resolvido/Realizado [INFERÊNCIA nos valores] | `chamadosac.prg:15` (`laSituacao := {"P","R"}`) |
| STATUS | CHAR [INFERÊNCIA] | Sim | Status detalhado (distinto de SITUACAO) | `ganlib1.prg:50589` |
| CODCLI | CHAR | Sim | Código do cliente — FK `SCADGER.RCOD` | Comentário `// chamadocrm->CODCLI` em `chamadosac.prg:91` |
| CATEGORIA | CHAR | Sim | Categoria/detalhamento do chamado (ex.: contém "DEFEITO", "TROCA - COLETA") | `ganlib2.prg:85387-85388` |
| DESCRITIVO | CHAR/MEMO | Sim | Texto livre descrevendo o chamado | `ganlib1.prg:50592` |
| PRODUTO | CHAR | Sim | Código do produto relacionado — FK `ECADMAT` | `mat->(dbseek(chamadocrm->produto))` |
| PEDIDO | NUMBER(7) | Sim | Número do pedido relacionado — FK `FCARPED.CPED` | Ordem 1, `strzero(chamadocrm->pedido,7)` |
| FILPED | CHAR | Sim | Filial do pedido relacionado | Ordem 1 |
| TABELA | CHAR | Sim | Tabela/código de tabela do pedido | Ordem 1, `chamadocrm->tabela` |
| NUMERONF | NUMBER(6) | Sim | Número da NF relacionada — FK `FRSAID.SNUMDOC` | `ganlib3.prg:60527` |
| FILNF | CHAR | Sim | Filial da NF relacionada | `ganlib3.prg:60527` |
| SERIENF | CHAR | Sim | Série da NF relacionada | `ganlib3.prg:60527` |
| DATANF | DATE [INFERÊNCIA] | Sim | Data da NF relacionada | Lista de campos únicos |
| USUARIO | CHAR | Sim | Usuário que registrou/atendeu o chamado | `ganlib1.prg:50588` |
| PFGQ | CHAR/NUMBER [INFERÊNCIA] | Sim | Campo não identificado com precisão (possível sigla de processo interno) | Lista de campos únicos |

### Relacionamentos
- `CODCLI` → `SCADGER.RCOD`
- `PRODUTO` → `ECADMAT` (via `mat->` alias)
- `FILPED + PEDIDO + TABELA` → `FCARPED` (cabeçalho de pedido)
- `FILNF + NUMERONF + SERIENF` → `FRSAID` (nota fiscal de saída)

### Rotinas .prg relevantes
- `chamadosac.prg` — extração de chamados do SAC para CSV, com todos os campos relacionados
  (cliente/endereço/produto/pedido/NF)
- `crmintegrator.prg` — integração com sistema de CRM externo, ordenado por número de chamado + item
- `analise_sercon.prg` — cruza chamados com pedidos/notas para análise de "sercon" (serviço/conserto?)
- `ganlib1.prg` (linhas ~50547-50592, ~78601-78643) — geração de histórico de ocorrências do produto
  a partir de chamados CRM
- `ganlib2.prg` — vincula chamado de troca/defeito à expedição do pedido
- `ganlib3.prg` — processa chamados por situação+período, cruzando com `FRSAID`
- `libintegra.prg` — integração batch, busca chamado por chave de pedido

### Observações / Inferências assumidas
- Migração para Oracle documentada explicitamente nos comentários do código
  (`// ** RFS36907 - SP04 - Migracao Oracle - (chamadocrm) - Ademir Pereira`).
- Valores de `SITUACAO` (`"P"`/`"R"`) inferidos do array `laSituacao` em `chamadosac.prg`; significado
  exato de cada letra (Pendente/Realizado, ou Pendente/Reaberto) não confirmado.

---

## CONHEC
**Propósito de negócio:** Conhecimento de Transporte (CT-e) — registra o frete cobrado por
transportadora por fatura/nota fiscal, com tributos (ICMS, PIS, COFINS) e vínculo à nota fiscal e ao
romaneio de saída. Está em processo de migração/renomeação para `TCONHEC` em Oracle.
**Prefixo de campos:** `TC`.
**Chave de consulta / índice principal:**
- Ordem 1 → `STR(TCEMP,1) + TCFIL + TCCODT + STR(TCFAT,8)` (empresa + filial + transportadora + fatura)
- Ordem 2 → `STR(TCEMP,1) + TCFIL + TCCODT + STR(TCCONHEC,9) + STR(TCNF,9)` (empresa + filial +
  transportadora + nº do conhecimento + nº da NF)
- Ordem 3 → `STR(TCEMP,1) + TCFIL + STR(TCNF,9) + TCSERIE` (empresa + filial + nº NF + série) — usada
  para localizar o conhecimento a partir da nota fiscal de saída

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TCEMP | NUMBER(1) | Não (parte da PK) | Código da empresa | `Str(frsaid->semp,1)` |
| TCFIL | CHAR | Não (parte da PK) | Filial | `frsaid->sfil` |
| TCCODT | CHAR | Sim (parte de ordens 1/2) | Código da transportadora — FK `SCADGER.RCOD` | `tfretrom->rtransp`, `cCodTrans` |
| TCFAT | NUMBER(8) | Sim (parte da ordem 1) | Número da fatura de frete | `Str(vnfat,9)`/`Str(nfat,8)` (comprimento observado varia — ver observações) |
| TCCONHEC | NUMBER(9) | Sim (parte da ordem 2) | Número do Conhecimento de Transporte (CT-e) | `Str(vCONHEC,9)` |
| TCNF | NUMBER(9) | Sim (parte das ordens 2/3) | Número da nota fiscal vinculada | `Str(frsaid->snumdoc,9)` — "Aumento do número da nota para 9" (comentário indica campo foi expandido de menos dígitos para 9) |
| TCSERIE | CHAR | Sim (parte da ordem 3) | Série da nota fiscal vinculada | `frsaid->sserie` |
| TCSERIEFAT | CHAR [INFERÊNCIA] | Sim | Série da fatura de frete | Lista de campos únicos |
| TCDATA | DATE [INFERÊNCIA] | Sim | Data do conhecimento/frete | Lista de campos únicos |
| TCMERC | NUMBER (precisão não confirmada) [INFERÊNCIA] | Sim | Valor da mercadoria transportada | Lista de campos únicos |
| TCPESO | NUMBER (precisão não confirmada) [INFERÊNCIA] | Sim | Peso da carga | Lista de campos únicos |
| TCVOL | NUMBER [INFERÊNCIA] | Sim | Quantidade de volumes | Lista de campos únicos |
| TCVLRF | NUMBER (precisão não confirmada) [INFERÊNCIA] | Sim | Valor do frete | Lista de campos únicos |
| TCALQ_ICM | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota de ICMS do frete | Lista de campos únicos |
| TCALQ_PIS | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota de PIS do frete | Lista de campos únicos |
| TCALQ_COF | NUMBER (percentual) [INFERÊNCIA] | Sim | Alíquota de COFINS do frete | Lista de campos únicos |
| TCFLAGCTB | CHAR/LOGICAL [INFERÊNCIA] | Sim | Flag de contabilização | Lista de campos únicos |
| TCUSER | CHAR [INFERÊNCIA] | Sim | Usuário responsável pelo lançamento | Lista de campos únicos |

### Relacionamentos
- `TCEMP + TCFIL` → `GANEMP.GCOD + GANEMP.GFILIAL`
- `TCCODT` → `SCADGER.RCOD` (transportadora)
- `TCEMP + TCFIL + TCNF + TCSERIE` → `FRSAID` (nota fiscal de saída)

### Rotinas .prg relevantes
- `gan_5d.prg` — módulo principal de gestão de fretes/conhecimentos (múltiplas ordens de busca, cadastro
  e baixa de fatura de transportadora)
- `dh_estornar_fatura.prg` — estorno de fatura de frete
- `canc_fret.prg` — cancelamento de frete, remove/ajusta registros de `CONHEC`

### Observações / Inferências assumidas
- **Migração em andamento**: código verifica `IsTableOracle("tconhec")` (nome com prefixo `T`) — a
  tabela pode já estar renomeada para `TCONHEC` em Oracle; documentação futura deve validar o nome
  real da tabela em produção.
- Comprimento de `TCFAT` observado como `Str(...,8)` em um ponto e `Str(...,9)` em outro (`vnfat,9` vs
  `nfat,8`) — possível inconsistência histórica de tamanho de campo entre versões do código; marcado
  como **[INFERÊNCIA]** quanto ao tamanho exato atual.
- Comentário recorrente "Aumento do número da nota para 9" (Bruno Pereira, 18/05/2015, Projeto CT-e)
  confirma que `TCNF` foi alterado de um tamanho menor para 9 dígitos nessa migração — atenção ao
  reescrever: código antigo pode ter resíduos de `Str(...,6)`.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    GANEMP ||--o{ SCADGER : "vendedor/filial (RVEND, contexto)"
    GANEMP ||--o{ GANSENHA : "filial de lotação (SFILIAL)"
    GANEMP ||--o{ ECADECF : "EEMP+EFIL"
    GANEMP ||--o{ CONHEC : "TCEMP+TCFIL"

    SCADGER ||--o| SCADGERC : "ECOD = RCOD (complemento)"
    SCADGER ||--o{ SCADGERE : "RECOD = RCOD (endereços entrega)"
    SCADGER }o--|| SCADCID : "RCID -> DCOD"
    SCADGER ||--o{ CHAMADOCRM : "CODCLI = RCOD"
    SCADGER ||--o{ CONHEC : "TCCODT = RCOD (transportadora)"
    SCADGER ||--o{ ECADREP : "(fornecedor/produto, contexto)"

    SCADCID }o--|| SCADIBGE : "DIBGE -> CODIGO"
    SCADCID ||--o{ SCADDNE : "DCOD (ordem 5)"

    ECADMOV ||--o{ CONHEC : "tipo de documento (contexto)"

    CHAMADOCRM }o--|| ECADMAT : "PRODUTO"
    CHAMADOCRM }o--|| FCARPED : "FILPED+PEDIDO+TABELA"
    CHAMADOCRM }o--|| FRSAID : "FILNF+NUMERONF+SERIENF"

    CONHEC }o--|| FRSAID : "TCEMP+TCFIL+TCNF+TCSERIE"

    ECADREP }o--|| ECADMAT : "RCOD (produto)"
    ECADNCM }o--|| ECADMAT : "CODGAN"

    SCADGER {
        char RCOD PK
        char RNOM
        char RCGC
        char RPESSOA
        number RCID FK
        char RBLOQ
        number RLIMCRED
    }
    SCADGERC {
        char ECOD PK_FK
        char EEMAIL
        char EEMAIL2
    }
    SCADGERE {
        char RECOD PK_FK
        number RESEQPERF PK
        number RECIDET FK
        char RECEPET
    }
    SCADCID {
        number DCOD PK
        char DCID
        char DUF
        number DIBGE FK
    }
    SCADDNE {
        char CEP PK
        char LOGRAD
        char BAIRRO
        number DCOD FK
    }
    SCADIBGE {
        number CODIGO PK
        char NOME
        char UF
    }
    GANEMP {
        number GCOD PK
        char GFILIAL PK
        char GNOM
        char GCGC
        char GEST
        number GMUNIBGE FK
    }
    GANSENHA {
        char SCODIGO PK
        char SNOME
        char SNOMEREAL
        number SCRACHA
        char SCARGO
    }
    ECADMOV {
        char TCOD PK
        char TDESC
        number TC_EST
    }
    ECADREP {
        char RCOD PK
        char RUF PK
        char RFIL PK
    }
    ECADECF {
        number EEMP PK
        char EFIL PK
        char ENUMSERIE PK
    }
    ECADNCM {
        char CODGAN PK
        char CODNCM
    }
    CHAMADOCRM {
        number NROCHAMADO PK
        number NROITEM PK
        char CODCLI FK
        char PRODUTO FK
        char SITUACAO
    }
    CONHEC {
        number TCEMP PK
        char TCFIL PK
        char TCCODT FK
        number TCFAT
        number TCCONHEC
        number TCNF FK
    }
```
