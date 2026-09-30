# gan-cadastros

Reescrita em **Java (Spring Boot)** de onze módulos do sistema GAN (ERP legado em
xHarbour/Harbour da Fast Shop S.A.): **Cadastros**, **Estoque**, **Trocas e Devoluções**,
**Catálogo de Produtos**, **Vendas/PDV/Comissões**, **Financeiro**, **Preços/Frete/Parâmetros**,
**Integrações Externas/RH/Diversos**, **Lista de Casamento**, **Fiscal Saída** e **Fiscal Entrada
e EDI de Compras**. Os primeiros dez seguem o escopo original de Fase 3 definido em
[`docs-claude/00-visao-geral.md`](../docs-claude/00-visao-geral.md); Fiscal Entrada/EDI é uma
expansão desse escopo, decidida após o décimo módulo fechar todo o backlog planejado.

Pipeline seguido para cada módulo:

| Fase | O quê | Onde |
|---|---|---|
| 1 | Modelo de dados (194 tabelas, engenharia reversa do código-fonte) | [`docs-claude/data-model/`](../docs-claude/data-model/) |
| 2 | Regras de negócio (lidas diretamente do código, não só nomes de campo) | [`docs-claude/business-rules/`](../docs-claude/business-rules/) |
| 3 | Este código | aqui |

## Módulo Cadastros

Prioriza **profundidade sobre amplitude**: 6 entidades centrais (não as 14 tabelas do domínio
completo da Fase 1), com as regras de negócio da Fase 2 de fato implementadas, testadas e
citando a fonte legada em cada decisão de design.

**Implementado:**
- `Pessoa` (SCADGER) — cadastro de cliente/fornecedor/transportadora
- `Empresa` (GANEMP) — empresa/filial
- `Usuario` + `HistoricoSenha` (GANSENHA + ULTSENHAS) — login e política de senha
- `Cidade`, `MunicipioIbge`, `CepEndereco` (SCADCID, SCADIBGE, SCADDNE) — geografia/CEP
- Validação real de CPF/CNPJ (dígito verificador) — o legado só validava formato
- Consolidação dos 4 mecanismos de bloqueio de crédito do legado num único estado (`CreditoService`)
- Política de senha idêntica à documentada (8-13 caracteres, letra+número+especial, sem reuso das últimas 8)
- Autenticação JWT + BCrypt (substitui a cifra reversível `LE_CRIPTO` do legado — achado 🔴 da Fase 2)
- `LogAlteracaoCliente`/`LogAlteracaoClienteService` — auditoria de bloqueio/desbloqueio
  (equivalente ao gatilho de `LOG_CLI` mais usado no legado, `ToggleCustomerBlock`), com duas
  correções deliberadas de achados da Fase 2 (docs-claude/business-rules/10c-crm-correios-
  normativos-diversos.md, §3.2/§3.3): log **diferencial** (só grava quando o valor realmente
  muda, corrigindo o registro de log repetido a cada chamada mesmo sem mudança de estado) e
  gravado **na mesma transação** da mutação real (corrigindo o legado, que commitava o log antes
  de confirmar o bloqueio/desbloqueio em si — uma falha depois deixava um log afirmando uma
  alteração que não ocorreu)
- API REST: cadastro/consulta/bloqueio/desbloqueio de pessoa, busca de CEP, login, troca de senha,
  consulta do histórico de auditoria

**Deliberadamente fora desta primeira versão:**
- `SCADGERE`/`SCADGERC` (endereços de entrega alternativos, e-mails/contatos adicionais)
- `ECADMOV`/`ECADREP`/`ECADECF`/`ECADNCM`/`CHAMADOCRM`/`CONHEC` (as 8 tabelas restantes da Fase 1)
- Integração real com SAP/RM/e-commerce (documentada na Fase 2, não implementada — precisa de
  contrato de integração real, não só a regra de negócio)
- Criação automática de cidade via API dos Correios (mudança de comportamento de 2026,
  aguardando confirmação do time de negócio — ver `CepService`)
- Perfis de acesso/alçada completos (`GANSAFETY`/`GANSAFEMOD`) — hoje só um `grupo` simples vira role

## Módulo Estoque

Segundo módulo do pipeline, escolhido para provar que o processo generaliza além de Cadastros.
Baseado em [`docs-claude/data-model/04-estoque-movimentacao-wms.md`](../docs-claude/data-model/04-estoque-movimentacao-wms.md)
e [`docs-claude/business-rules/03-estoque-indice.md`](../docs-claude/business-rules/03-estoque-indice.md)
(+ 03a-03d).

**Implementado:**
- `Produto` (MAT/ECADMAT) — cadastro mínimo, só o necessário para o módulo de estoque funcionar
- `Estoque` (ESTOQ) — saldo por empresa/filial/produto, com distinção `quantidadeInicial` vs.
  `quantidadeAtual` preservada da Fase 1 (somar direto causa duplicação, achado do legado)
- `MovimentoEstoque` (EMOVIMTO) — livro-razão imutável de movimentações
- `ReservaEstoque` (ESTOQRES) — reserva com expiração configurável
- `MovimentoEstoqueService` — equivalente a `ATUAL_STOCK()` do legado, **corrigindo
  deliberadamente** o achado 🔴 da Fase 2: nunca assume "saída" por default quando o tipo de
  movimento vem ausente (o legado assumia; aqui é erro explícito)
- `CustoMedioService` — custo médio ponderado móvel, recalculado automaticamente a cada entrada
  (o legado tinha essa rotina desabilitada — `cor_media.prg`/`cor_media2016.prg` — e dependia de
  importação manual de CSV)
- `ConciliacaoEstoqueService` — equivalente a `cor_est3.prg`, mas **só diagnóstico** (não
  autocorrige silenciosamente como o legado fazia) e **não depende de nenhuma função externa não
  localizada** — resolve de forma limpa o achado 🔴 sobre `SelEstoq()` não ter definição em
  lugar nenhum do código-fonte legado disponível
- API REST: cadastro de produto, consulta de saldo, registro de movimento, reserva/liberação,
  relatório de conciliação

**Deliberadamente fora desta primeira versão:**
- Rastreamento serializado (IMEI/hexa) e WMS/romaneio (`03b`) — módulo à parte se necessário
- As ~10 regras de expiração de reserva por tipo/sessão/filial do legado (`res_tecn.prg`) —
  simplificadas para uma única política configurável (`gan.estoque.reserva.horas-validade-padrao`)
- Transferência entre filiais e integração EDI de compras (`03d`) — é um fluxo de negócio
  inteiro, não só uma função
- Localização física por "rua" de armazém (as ~20 colunas `ELOCI`...`ELOCX` do legado) — só saldo
  agregado nesta versão

## Módulo Trocas e Devoluções

Terceiro módulo do pipeline. Baseado em
[`docs-claude/data-model/03-trocas-devolucoes-garantias.md`](../docs-claude/data-model/03-trocas-devolucoes-garantias.md)
e [`docs-claude/business-rules/04-trocas-indice.md`](../docs-claude/business-rules/04-trocas-indice.md)
(+ 04a-04d) — o domínio mais rico em regras de negócio "vivas" documentado até aqui: um único
programa legado (`trocas.prg`, ~21.800 linhas) concentra praticamente toda a lógica de troca,
devolução e cancelamento de venda.

**Implementado:**
- `Troca` (FTROCAS) — cabeçalho da ficha, com tipo/subtipo/status/avaliação física do produto
- `TrocaItem` (FTROCAS_CP), `NumeroSerieTroca` (FTROCAS_D), `OrdemColeta` (FTROCAS_ORM),
  `DevolucaoParcial` (FRSDV)
- `RegraElegibilidadeService` — equivalente a `tr_regra_troca()`: prazos (7/15/30/45 dias),
  regra do CDC art. 49 (arrependimento), Lista de Casamento, avaliação física residual
  (lacre/embalagem/avaria/mau uso) com cobrança de taxa administrativa
- `AprovacaoTrocaService` — alçada de aprovação **por papel/grupo** (ADMIN/SAC/GERENTE/
  CORPORATIVO), substituindo as dezenas de listas de usuários hardcoded por nome do legado
- `TaxaAdministrativaService` — cálculo do valor-piso de crédito (10%/30%/27,1%, configuráveis)
- `OrdemColetaService` — geração e cancelamento de ORM (`gera_orm`/`cancela_orm.prg`)
- `SaldoDevolucaoService` — controle de saldo já devolvido por NF/produto (`verif_s2()`)
- `RotaDevolucaoFiscalService` — decide entre `entradaPJ()` (PJ contribuinte) e `DigNFS2()` (não
  contribuinte), reaproveitando `IsContribuinteService` do módulo Fiscal Saída
- `MapeamentoTipoDocumentoDevolucaoService` — o mapeamento efetivo de `DigNFS2()` do tipo de
  documento da NF de venda original para o tipo da NF de devolução (R5→D5, RM/RB/RU→RR, VM→DV,
  N3→N4, W1/W5→W2, W3→W4)
- `PreCondicaoEmissaoNfs2Service` — os bloqueios de `verif_s2()`/`DigNFS2()` (ORM vinculada e não
  cancelada, NF S2 validada no SEFAZ ou em contingência)
- `EmissaoFiscalDevolucaoService` — **emite de verdade** a NF de devolução simplificada (rota não
  contribuinte), criando um registro real de `NotaFiscalEntrada` (módulo Fiscal Entrada) com
  numeração via `GeradorIdService`/`TipoDocumentoId.DOCINT` — não mais uma lacuna, ver "Correção
  deliberada" abaixo
- API REST: abertura de ficha, itens, captura de número de série, avaliação, aprovação,
  finalização, geração/cancelamento de ordem de coleta

**Correções deliberadas em relação ao legado** (ver Javadoc de cada classe para a citação
completa em `trocas.prg`):
- Cancelamento de nota fiscal FBA sempre bloqueado (regra oficial recente, DMND0002177)
- Cancelamento de ficha via ORM **não** cria mais uma ficha "órfã" automaticamente quando a
  ficha original não é encontrada — o legado passou a fazer isso em 24/09/2025 como paliativo;
  aqui a operação falha explicitamente
- Justificativa de desconto abaixo do piso é **realmente obrigatória** — o legado, quando
  faltava, preenchia sozinho um texto padrão ("O Aprovador nao informou porque baixou...")
- **Emissão fiscal real da NF de devolução deixou de ser uma lacuna** (item pendente listado em
  levas anteriores deste README): `EmissaoFiscalDevolucaoService` agora cria um registro real de
  `NotaFiscalEntrada` para a rota de cliente não contribuinte, reaproveitando os módulos Fiscal
  Saída (decisão de contribuinte) e Fiscal Entrada (numeração via `GeradorIdService`, persistência)
  em vez de deixar a emissão como TODO — ver detalhe abaixo

**Deliberadamente fora desta primeira versão** (ver Javadoc de `RegraElegibilidadeService`,
`OrdemColetaService` e `EmissaoFiscalDevolucaoService` para a lista completa):
- Exceções por marca/categoria específica (celular com chip, HP/Compaq, TeleVendas Retira em
  Loja, Click & Collect) e a regra de financiamento BNDES por condição de pagamento — o legado
  tem dezenas de ramos hardcoded para esses casos, não replicados aqui
- **Emissão fiscal pela rota PJ contribuinte** (`entradaPJ`/`prepara_nf`, `trocas.prg:2384-
  2703,6048-9911`, ~3.860 linhas de cálculo tributário item a item ICMS/IPI/PIS/COFINS) — a
  própria Fase 2 marca essas rotinas como "não lidas linha a linha" e recomenda levantamento
  dedicado antes de qualquer reimplementação; `EmissaoFiscalDevolucaoService` detecta essa rota e
  lança uma exceção explícita em vez de fabricar o cálculo. Só a rota de cliente **não**
  contribuinte (NF Série 2 simplificada, `DigNFS2`) está implementada.
- O mapeamento de tipo de documento da rota PJ contribuinte (tabela `xtpOri`/`xtpNovo` de
  `trocas.prg:5803-5804`) não está claramente extraído pela própria Fase 2 (lista valores de
  destino sem pares origem→destino inequívocos) — não replicado sem leitura dedicada do
  código-fonte
- Vínculo de ORM com pedido "Troca por Crédito" (TP) usado como forma de pagamento em nova
  venda — depende do módulo Vendas/PDV
- A incerteza sobre a regra de "cortesia perdida após a 2ª troca" (`SUPDIGCORT`) não é resolvida
  aqui — a Fase 2 já confirmou que a função que a implementaria é código morto no legado

## Módulo Catálogo de Produtos

Quarto módulo do pipeline. Baseado em
[`docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md`](../docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md)
e [`docs-claude/business-rules/06-catalogo-indice.md`](../docs-claude/business-rules/06-catalogo-indice.md)
(+ 06a/06c) — estende a entidade `Produto` já criada pelo módulo Estoque (mesma tabela `MAT`/
`ECADMAT`, mesma chave `MFAB+MCOD`) em vez de duplicá-la, adicionando os campos de ciclo de
vida comercial e custo de reposição.

**Implementado:**
- `Produto` — estendido com ciclo de vida (`foraDeLinha`/`dataForaDeLinha`, `substituido`,
  `skuProdutoSubstituto`, `bloqueioPedidoAntecipado`) e custo de reposição
  (`custoReposicaoPresente`/`Avp`, `custoComJuros`, `custoRetidoAtual`/`Anterior`)
- `CodigoBarras` (ECADBAR) — vínculo produto↔EAN
- `CadastroProdutoValidator` — equivalente a `MDM_valida_CadProd()`: desde ~2013/2014 o cadastro
  de produto no legado é recebido via MQ do MDM (Master Data Management), não digitado em tela;
  a própria Fase 2 recomenda basear o "Create/Update Product" do sistema novo nessa função, não
  nas telas manuais — subconjunto representativo de ~15 das ~30 regras do legado (chave, EAN,
  regras cruzadas de importação/IPI, caixa master)
- `CodigoBarrasService` — dígito verificador EAN-13 (algoritmo corrigido), geração de EAN
  interno Fast Shop, checagem de duplicidade **bidirecional** (EAN↔produto)
- `CicloVidaProdutoService` — fora de linha (`CUST2_10`), reativação de substituído
  (`alt_old.prg`), bloqueio automático de pedido antecipado via EDI de disponibilidade do
  fornecedor (`ediimp.prg`)
- `CustoReposicaoService` — variantes de custo "presente"/"AVP"/"com juros" e a rede de
  segurança de custo retido quando o consolidado vem zerado/inválido
- `CustoConjuntoService` — custo de kit/conjunto como soma ponderada dos componentes
- `RegraComissaoRevetbService` — a cascata de comissão hardcoded de `revetb.prg` (formação de
  preço de venda em `FTABPR`), extraída para configuração explícita e testável — distinta,
  deliberadamente **não harmonizada**, de `RegraComissaoTabelaPrecoService` (módulo Preços/Frete/
  Parâmetros, `rtabelaE`): as duas cascatas divergem em pontos específicos (exceção "linha AR
  exceto tabela LC" só em `revetb`; bucket "linha M1" só em `rtabelaE`) e cada serviço replica
  exatamente o que sua própria fonte documenta
- `CalculoPrecoVendaRevetbService` — a fórmula de markup de `rtabela_rev()` (`BPRECO1`/`BPRECO2`/
  `BPRECO3`/`BJUR`/`BMARG`)
- `PisoAbsolutoPrecoService` — o piso do preço "gerência" pelo custo, **replicando literalmente**
  uma imprecisão do legado (`int(custo+0,9)` não é um `CEILING` comum — uma fração de custo menor
  que 0,1 é descartada em vez de arredondada para cima)
- `ValidacaoLimitesPrecoRevetbService` — exclusão de linha de `FTABPR` por limites inválidos
  (`bgerlim`/`bvenlim` ≤ 0)
- `TagAprovacaoPrecoRevetbService` — a tag de auditoria automática `BAPROV` (**não** é gate de
  aprovação humana — achado 🔴 herdado, ver abaixo)
- API REST: ciclo de vida de produto, cadastro de código de barras, validação de payload de
  cadastro

**Correção deliberada em relação ao legado** (achado 🟡 da Fase 2 — bug de checksum de EAN): o
legado tem duas funções de dígito verificador, `digean()` (com bug documentado no próprio
código-fonte pelo autor: "a funcao DIGEAN esta errada!") e `digean2()` (corrigida) — mas o
gerador de EAN interno (`gera_ean()`) continua usando a função com bug. Esta reescrita usa
exclusivamente o algoritmo correto, tanto para validar quanto para gerar. A verificação também
pegou um caso que a implementação ingênua do checksum deixaria passar: `"0000000000000"` bate
matematicamente no algoritmo EAN-13 padrão, mas não é um código de barras real — o legado
rejeita esse valor com uma exceção explícita (`vdean2()`), replicada aqui.

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- A variante de custo "bonificada" (`_BNF`, CDPB) — a Fase 2 já documenta que a regra de
  elegibilidade a essa variante foi comentada no legado e substituída por verdadeiro
  incondicional, forte candidato a bug não confirmado; não replicada até validação do time de
  precificação
- Múltiplos códigos de barras por produto (caixa master, até 8 por produto) — só o EAN principal
  de consumo é modelado (relação 1:1)
- **De `revetb.prg`, o que sobra depois desta leva**: a orquestração completa da rotina batch em
  si (guarda de execução única, filtro de tabelas elegíveis por régua `_encarg`/`_tabcorp`,
  remoção de itens de mostruário legado, o agendamento semanal via `GravaJob`/`dow(date())=5`) —
  as 5 regras de decisão que a compõem (comissão, fórmula de preço, piso, exclusão por limite,
  tag de aprovação) já estão implementadas e testadas, ver "Implementado" acima. Duas questões de
  negócio permanecem sem resposta na própria Fase 2, não resolvidas aqui: a semântica exata de
  `BPRECO2`/`BPRECO3` (fatores fixos `0,82/0,88` e `0,82/0,93`, sem comentário que confirme a que
  modalidade/canal correspondem) e a confirmação de que a formação de preço é 100% automática sem
  nenhuma alçada humana (achado 🔴 já listado nos "Próximos passos" do README, um dos 3 casos
  confirmados de aprovação automática sem gate, junto de `edifat.prg`/Financeiro e
  `rtabelaE`/Preços)
- ~15 das ~30 regras de `MDM_valida_CadProd()` (dimensões físicas, categorias de seguro/
  garantia) — dependem de tabelas/limites não documentados com precisão suficiente na Fase 2

## Módulo Vendas/PDV/Comissões

Quinto módulo do pipeline. Baseado em
[`docs-claude/business-rules/05-vendas-pdv-indice.md`](../docs-claude/business-rules/05-vendas-pdv-indice.md)
(+ 05b) — o maior módulo documentado até aqui (78 arquivos candidatos, ~3.400 linhas de
documentação, cobrindo PDV/Caixa/TEF, comissão de vendedor, base de vendas/cupom/metas e
agendamento de serviço/integrações e-commerce). Segue o mesmo princípio de **profundidade sobre
amplitude** do módulo Cadastros: esta primeira versão cobre só o motor de comissionamento
(sub-tema 05b) — PDV/Caixa/TEF, base de vendas/cupom/metas e agendamento/integrações e-commerce
ficam fora, ver abaixo.

**Implementado:**
- `ReguaService` — equivalente a `Regua()`/`F_Grava_Valor_Regua` (`gan_regua.prg`): mecanismo
  transversal de parâmetros chave/lista-de-valores usado por praticamente todo o GAN (não só
  comissão), com cache em memória (TTL opcional, configurável), réguas "especiais" sem separador,
  e fail-fast em régua não configurada
- `ComisProdService` — equivalente a `ComisProd()` (`ganlib2.prg:56133-56278`): cascata de decisão
  de comissão de serviço com 12 regras ordenadas (primeira condição verdadeira decide, as demais
  não são avaliadas) — automação, GIAR, instalação, garantia, seguro (com o corte "Nova
  Seguradora"), combo, NIO, Suporte Digital, POSA
- `ComissaoMistaService` — ciclo de apuração (dia 24 a dia 23, não o mês calendário), percentual
  por categoria de item (acessório/produto/serviço/habilitação) e acréscimo por faturamento acima
  do teto — equivalente a `CalculaPeriodoVigenciaComissao`/`ComissaoMista_PercComissao`/
  `AcrescimoComissaoMista` (`lib_m1.prg`, `ger_extrvend.prg`)
- `ComissaoCruzadaFastLifeService` — os três percentuais fixos de comissão cruzada do canal Fast
  Life Arquitetos (repasse origem/destino 1,1%/0,4%, coordenador 0,2%, representante comercial
  0,3%), extraídos para configuração explícita (`gan.comissoes.fastlife.*`) em vez de ficarem
  hardcoded sem régua — só aplica os percentuais; a busca do registro de repasse/vigência
  (`FFL_COMIS`/`FFL_COORD`/`REPRCOM`) é resolvida por quem chama
- API REST: consulta/gravação de régua, cálculo de comissão de serviço, ciclo/percentual/
  acréscimo de Comissão Mista

**Correção deliberada em relação ao legado**: o legado, ao encontrar uma régua desconhecida num
contexto interativo, encerra a aplicação inteira (`close all` + `break`). Numa API web isso
derrubaria o servidor para todos os usuários — aqui vira uma exceção de negócio por requisição,
preservando a intenção de "nunca assumir vazio silenciosamente" sem o efeito colateral.

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- PDV/Caixa/TEF (`05a`) inteiro — inclui o achado 🔴 da Fase 2 sobre `LancaFinanceira` (Oracle e
  DBF bloqueiam/liberam a mesma condição de forma invertida), que precisa de validação do time
  antes de qualquer porte
- Base de Vendas/Cupom Fiscal/Metas (`05c`) e Agendamento de Serviço/Integrações E-commerce (`05d`)
- Os motores completos de comissão M1 (`M1_CalcPercComis`/`M1_COMISSAO_ATENDENTES`) e a
  elegibilidade de Comissão Mista por cargo/lotação (`ComissaoMista_ValidaVendedor`/`RHVENDED`) —
  `ComisProdService`/`ComissaoMistaService` aceitam o percentual/elegibilidade já resolvidos por
  quem chama, em vez de recalculá-los
- `GravaExtrato()`/`EXTRVEND` (job batch que materializa cada evento comissionável) — upsert por
  chave natural com 23 parâmetros posicionais, 18 tipos de evento; não portado nesta primeira
  versão
- Política de Remuneração de gerente (`AnalisaPoliticaRemuneracao`, `ganlib5.prg:36222-36622`) —
  regime de bônus totalmente separado da comissão do vendedor (piso "Fixar Gerente"/"Fixar
  Vendedor" por item, classificação de acessório/serviço anexado, tabela de percentuais por
  combinação de quantidade `PERC_POLITICA_REMUNERACAO`, rateio entre gerentes elegíveis) — porte
  completo exigiria modelar 3 tabelas não mapeadas (`PERC_POLITICA_REMUNERACAO`,
  `GOLDEN_PRODUCT`, `LOG_PED_FIXAR_PRECO`), maior que o que cabe numa leva de extração de
  configuração; candidato a leva própria dedicada, não feito aqui
- Campanha "Produto Ouro" (`GOLDEN_PRODUCT`/`comissaoProdOuro`) e sua persistência em `VMBASE` —
  mesma dependência de tabela não mapeada acima; a comissão cruzada Fast Life (já implementada,
  ver "Implementado") não depende dela e por isso foi extraída separadamente

## Módulo Financeiro

Sexto módulo do pipeline. Baseado em
[`docs-claude/business-rules/07-financeiro-indice.md`](../docs-claude/business-rules/07-financeiro-indice.md)
(+ 07a) — mesmo princípio de **profundidade sobre amplitude**: esta primeira versão cobre só
Contas a Receber/Liberação de Crédito (sub-tema 07a), complementando diretamente o `CreditoService`
já existente no módulo Cadastros. Boletos bancários, pedido de compra/nota de débito e liberação de
NF de entrada/ocorrências (07b-07d) ficam fora, ver abaixo.

**Implementado:**
- `TituloReceber` (TCREC) — título de contas a receber; valor negativo representa um crédito de
  devolução/troca/nota de crédito
- `LiberacaoCredito` (FLIBCRED) — autorização de uso de um crédito por alçada
- `CreditoElegibilidadeService` — critério único de "crédito elegível a liberação"
  (`RVAL<0`+`!RBAIX`+`RUSERBX` vazio+`RDOCTIP` nas réguas de crédito), unificando 6 cópias
  espalhadas do mesmo critério no legado
- `StatusCreditoService` — máquina de estados calculada dinamicamente (`A_LIBERAR`/`LIBERADO`/
  `BAIXADO`), equivalente a `RetStatusCred`
- `AlcadaCreditoService` — combina por união a alçada por gerência de tabela (`SGANGER`, com as
  regras especiais de E-commerce/Corporativo/Lista de Casamento) e a régua `_ALCADA_CREDITO`
- `LiberacaoCreditoService` — efetivação da liberação (equivalente a `LiberarCredito`), incluindo
  re-liberação de crédito já liberado
- `BaixaTituloService` — baixa manual de caixa com rateio de pagamento parcial vs. total
  (equivalente a `cxb_cr_Baixar`)
- `EstornoPixService` — baixa automática parcial-acumulativa por estorno PIX (equivalente a
  `baixaDevEstornoPix`)
- `TransferenciaTitularidadeCreditoService` — transferência de titularidade de crédito entre
  clientes (equivalente a `movcredito.prg`)
- `PrazoValidadePedidoBoletoService` — equivalente a `LifeTimePedido()`: quantos dias um pedido
  pendente de pagamento por boleto fica "vivo" antes de expirar (padrão 6 dias; regra corporativa
  PJ; tabela "61" com regra própria de 90 dias sem relação com boleto). Autocontida — extraída
  independentemente do resto de 07b (que segue fora, ver abaixo) porque não depende de
  `BOL_REGISTRO` nem do módulo PDV/Caixa ainda não implementado
- API REST: criação/consulta de título, liberação, baixa manual, estorno PIX, transferência de
  titularidade, cálculo de alçada

**Correção deliberada em relação ao legado (achado 🔴 da Fase 2)**: `movcredito.prg` transfere a
titularidade de um crédito financeiro **sem qualquer verificação de alçada** — o único controle no
legado era a restrição de acesso ao menu (originalmente liberado só para uma usuária específica) e
um log textual pós-fato. `TransferenciaTitularidadeCreditoService` exige a mesma verificação de
alçada por tabela usada na liberação de crédito comum, já que a Fase 2 não encontrou justificativa
de negócio documentada para um controle mais fraco nesse fluxo.

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- Resto de 07b — dois modelos completamente diferentes de boleto ("sem registro" via arquivo de
  retorno do banco, cujo núcleo `procRetBoleto` emite NF de verdade e lança no caixa — depende do
  módulo PDV/Caixa `05a`, ainda fora de escopo; "com registro"/Cobrança Escritural via SAP, que
  depende da tabela `BOL_REGISTRO` não documentada na Fase 1) — e a ambiguidade de
  `RETBOLBRAD.STATUS='C'` (usado tanto para sucesso quanto para erro terminal, distinguíveis só
  pelo texto de `OBS`) segue sem redesenho, ver "Próximos passos". Pedido de compra/nota de débito
  (07c) e liberação de NF de entrada/ocorrências/expiração de pedido (07d) também ficam fora
- `api-credit.prg` inteiro (API de crédito exposta ao site/app: `getCredits`, `releaseCredit`,
  `getPaymentStatusByCart`, `creditReservation`, `consultaReservaDV`) — depende de carrinho de
  compras e integração VTEX/logística (`TERRALIB`/`TERRAINHD`), fora de escopo
- Baixa automática em lote por reconciliação de caixa (`lista_pend_tcrec.prg`, cruza com
  `TLOJMOV`/`FSAPCTB`/SAP) e por atraso em cartão/meio eletrônico
  (`sustain_agingfinc_financ.prg`, que hoje só executa a baixa automática — o achado 🔴 da Fase 2
  registra que o CSV de aging que dá nome ao programa está com a geração desativada) — ambas
  dependem de integrações externas (caixa, SAP) não portadas
- Módulo de Concessão de Crédito a Parceiros (`DMND0002052`) — financiamento direto ao cliente por
  parceiro financeiro, mecanismo separado de `TCREC`/`RCREDUS`, não aprofundado na Fase 2
- Integração VTEX (Gift Card) e envio de e-mail de notificação da liberação — efeitos colaterais de
  infraestrutura/integração, não regra de negócio central

## Módulo Preços/Frete/Parâmetros

Sétimo módulo do pipeline. Baseado em
[`docs-claude/business-rules/08-precos-frete-parametros-indice.md`](../docs-claude/business-rules/08-precos-frete-parametros-indice.md)
(+ 08a, 08b, 08c, 08d) — mesmo princípio de **profundidade sobre amplitude**: esta versão cobre
Parâmetros Centrais do Sistema (08a: gerador de identificadores e rotação de série fiscal),
Natureza de Operação/Calendário/CFOP (08d: determinação de CFOP, feriados/dia útil, prazo de
remessa), o cálculo de frete cobrado do cliente (08c: cascata de tabela, fórmula por item, tipo
de transporte, portão de cobrança), o núcleo do frete a pagar à transportadora (08c, `FRETES` —
fechamento de cabeçalho, rateio por cubagem, efetivação), a importação de planos/preços de
celular (08b, `FCADCEL`/`FTABCEL`, "PriceZ") e o motor de recálculo de preço de `FTABPR` (08b,
`rtabelaE`/`confmatpr.prg`/`gertb_mp.prg`/`rot_dir.prg`). A parte financeira/contábil do frete a
pagar (08c, `TCTP`/contabilização/CT-e) e a gravação de preço via tela/rajada/agendamento
(`ProcessaRajadaGravarPreco`/`fGravaPreco`, dentro de 08b) ficam fora, ver abaixo.

**Implementado (08a — Parâmetros Centrais):**
- `ParametroFilial` (SPARAMTO, escopo mínimo) e `ContadorSequencia` (simula uma {@code SEQUENCE}
  Oracle por tipo+filial)
- `ConsultaIdService` — leitura somente-leitura do contador atual, equivalente a `ConsultaId()`
  — **nunca** incrementa
- `GeradorIdService` — gera e reserva o próximo identificador, equivalente a `PegaId()`,
  respeitando a mesma régua de feature-flag (`_SEQUENCES_INATIVAS`) que decide, por tipo de
  documento, entre o mecanismo novo (sequence) e o antigo (campo de `SPARAMTO` com lock)
- `RotacaoSerieService` — rotação automática de série fiscal ao esgotar o contador, equivalente a
  `GetNewSerie()`

**Implementado (08d — Natureza de Operação/Calendário/CFOP):**
- `DeterminacaoCfopVendaService` — CFOP de uma venda por UF origem/destino, contribuinte, Zona
  Franca de Manaus e substituição tributária, equivalente a `acfop()`
- `CfopService` — CFOP por tipo de movimento interno, equivalente a `Retorna_CfOP()`, com uma
  **tabela de decisão configurável** (`SufixoCfop`) no lugar dos 66 blocos `case` hardcoded do
  legado (ver correção deliberada abaixo)
- `FeriadoService` — as **duas** funções de feriado independentes do legado: `feriado()`
  (`TFERIADO` + lista fixa de 8 feriados nacionais) e `eh_feriado()`/`retorna_dia_util()`
  (`ECALEND`, granularidade nacional/estadual/municipal) — mecanismos que não se consultam
  mutuamente, preservados independentes aqui
- `PrazoRemessaService` — prazo de antecedência de emissão de remessa por filial e dia da semana
  da entrega, equivalente a `busca_prazo_remessa()`, com o padrão de 5 dias quando a filial não
  tem registro
- API REST: consulta/geração de ID, cálculo de próxima série, cadastro de parâmetro de filial,
  determinação de CFOP (venda e movimento), verificação de feriado/dia útil, prazo de remessa

**Implementado (08c — Cálculo de Frete Cobrado do Cliente):**
- `TabelaFreteService` — cascata de 4 níveis de busca em `ETABFRETE` (filial/tabela específica →
  curingas), equivalente a `ExisteTabelaFrete()`
- `CalcFreteService` — fórmula de frete por item (percentual sobre valor com arredondamento
  intermediário, ou mínimo por unidade quando não há percentual, sempre com piso do mínimo) e soma
  por pedido, equivalente a `CalcFret()`
- `DeterminacaoTipoTransporteService` — Frota Própria/Terceira Courier/Terceira Transportada,
  equivalente a `FindTipTransp()` (replicação literal da assimetria FTC/FTT, ver correção
  deliberada abaixo)
- `DeterminacaoCobrancaFreteService` — portão de decisão de `VrfFrete()`: isenção BNDES, alerta de
  transportadora cobrando na entrega, bloqueio de venda com frete em filial com equipamento fiscal
  (ECF/NFC-e/MFE/SAT), e validação de valor mínimo informado
- API REST: determinação de tipo de transporte, decisão de cobrança, cálculo de frete do pedido

**Implementado (08c — Frete a Pagar à Transportadora, `FRETES`, opção "MANUAL"/`trans1_1`):**
- `FechamentoFaturaFreteService` — validações de cabeçalho (vencimento futuro só na 1ª vez e
  sempre dentro de 31 dias, quantidade de conhecimentos/valor obrigatórios) e a condição composta
  de "somente consulta" (`isSomenteConsulta`), replicada literalmente do trecho de `trans1_1`
- `ReconciliacaoTotaisFaturaService` — totais oficiais da fatura são sempre o maior valor entre o
  gravado e o recalculado a partir dos conhecimentos, equivalente a `sffillDoccobArray()`
- `RateioFreteService` — rateio proporcional por cubagem entre as notas da fatura, com a última
  nota absorvendo o resíduo de arredondamento, equivalente a `frateioFrete()`
- `GeracaoTituloFreteService` — transição de estado de efetivação da fatura (gera só na primeira
  vez, reabertura só atualiza), equivalente ao trecho de confirmação de `trans1_1`
- API REST: validação de cabeçalho, reconciliação de totais, rateio, efetivação

**Implementado (08b — Tabela de Celular, `FCADCEL`/`FTABCEL`):**
- `ImportacaoPlanoCelularService`/`ValidacaoImportacaoPlanoService` — importação "tudo ou nada" do
  arquivo de cadastro de planos, com as validações e mensagens literais de `Imp_Planos()`
- `ImportacaoPrecoCelularService`/`ValidacaoImportacaoPrecoService` — importação "tudo ou nada" do
  arquivo de preços de celular×plano, equivalente a `Imp_PrecoCelPlanos()`, incluindo a geração da
  sequência técnica `CCODPLA` (`GeradorCodigoPlanoTecnicoService`, equivalente a
  `aCertCCodPla(pegaid("ftabcel"))`) — com a correção de nomenclatura confirmada pela Fase 2 de que
  esse campo **não** é o código de negócio do plano
- `DesativarPlanoService` — desativação em cascata (`FTABCEL`/`FCOMCEL`/`FCADCEL`) disparada por
  reimportação de plano inativo, equivalente a `DesativarPlano()`
- `DesativacaoPorRebateEsgotadoService` — segundo gatilho de desativação de `FTABCEL`, a partir do
  esgotamento de saldo de rebate (`DadosNfCel`)
- API REST: importação de planos, importação de preços, desativação por rebate esgotado

**Implementado (08b — Motor de Recálculo de Tabela de Preço, `FTABPR`):**
- `RegraComissaoTabelaPrecoService` — consolida num único serviço a cascata de comissão do
  vendedor duplicada em pelo menos 3 funções do legado (`rtabelaE`, `ProcessaRajadaGravarPreco`,
  `fGravaPreco`): garantia/seguro/quebra e "suporte digital" delegam a `ComisProdService` (módulo
  Vendas/PDV/Comissões, reaproveitado); NIO/instalação/entrega programada usa a regra fixa própria
  de `rtabelaE` (5%, ou 0% se o código contém `"COMBAT"`); produtos físicos usam a matriz por
  tabela/linha (`AR`→1,5%, `68/71/72/73/LC/PS`→0,5%, `58/92/FI`→0,5% só na filial 71, `74/AE`→0,5%,
  `S800`→3%, `EL/UT/PR`→1,75%, `M1`→2%, default 1%)
- `RecalculoPrecoService` — equivalente a `rtabelaE`: markup/preço calculado a partir do custo de
  reposição e dos componentes fiscais/comissão/ganho, recálculo condicional de `BPRECO1` por
  `nProc` (preserva preço digitado manualmente na tela), `BPRECO2`/`BPRECO3` derivados,
  aprovação automática por margem real embutida no preço final (nunca por lista hardcoded de
  nomes — ver correção deliberada abaixo), piso de preço nas filiais 75/76, exclusão do registro
  quando o preço fica negativo
- `SincronizacaoTabelaMestreService` — equivalente a `confmatpr.prg`: sincroniza 96/00→92/00
  quando um dos 6 campos-gatilho diverge, replica para 71/58/FI/PS com recálculo em cada uma
- `GeracaoPrecoRuaEstoqueService` — equivalente às partes 2-3 de `gertb_mp.prg`: cria preço nas
  ruas de estoque (75/76/77) sempre por herança do preço da filial padrão (nunca recalculado do
  zero), expurga linha sem alteração há mais de 6 dias e sem saldo físico correspondente
- `NivelamentoGarantiaInstalacaoService` — equivalente aos itens 2-3 de `rot_dir.prg`: garante
  linha em branco de garantia/instalação em cada tabela elegível, espelhando a tabela 96
- API REST: consulta por tabela, recálculo pontual de um item

**Correções deliberadas em relação ao legado:**
- O caminho legado usava `RLock()` num laço de espera indefinida, sem timeout (achado 🔴 da
  Fase 2). Aqui o lock pessimista via JPA usa o timeout padrão do banco/driver.
- `NFS2` não tinha, no legado, **nenhuma** proteção contra estouro do contador ("incremento
  simples, sem rollover" — achado explícito da Fase 2, candidato a corrupção de dado). Esta
  reescrita aplica a mesma proteção de reinício em 1 já usada por `NFSERVICO`/`NFCE`.
- **Bug `[C3]` de `Retorna_CfOP()` corrigido estruturalmente, não só pontualmente**: o legado tinha
  o tipo de movimento `"R2"` (devolução de venda) duplicado em dois blocos `case`, e o `do case`
  sempre casava com o primeiro (que ignorava substituição tributária) — o próprio autor escreveu
  uma versão corrigida (`Retorna_CfOP_New`) que nunca chegou a ser chamada em produção. Em vez de
  portar os 66 blocos `case` (replicando o risco de duplicidade que causou o bug), `CfopService`
  usa uma tabela de decisão com chave única `(tipoMovimento, comSubstituicaoTributaria)` — essa
  classe de bug é estruturalmente impossível de reproduzir nesse desenho.
- `RecalculoPrecoService` (08b) nunca usa a lista hardcoded de nomes de ex-funcionários
  (`"MARIE_JULIO_MILTON_MARIO"`/`"MARIE_JULIO_"`) que `rtabelaE` usa para decidir se `BAPROV` deve
  ser limpo/reavaliado (achado 🔴 da Fase 2, mesmo padrão de risco já visto em Cadastros e Lista de
  Casamento) — a pendência de aprovação é associada ao login recebido por parâmetro
  (`ContextoRecalculoPreco#aprovadorLogado`), resolvido pela autorização de papel de quem chama.

**Replicação literal não corrigida em `DeterminacaoTipoTransporteService` (08c)**: a classificação
FTC vs. FTT de `FindTipTransp()` é assimétrica entre os dois ramos (transportadora do item
encontrada em `ECIDENTCEP` → FTC; transportadora de retirada encontrada em `SCADGER` → FTT, o
oposto) — a própria Fase 2 marcou como "validação humana recomendada", não como bug confirmado, por
isso a assimetria é replicada tal como está, não "corrigida" por suposição.

**Simplificação deliberada em `DesativarPlanoService` (08b)**: o legado descreve a desativação de
`FCOMCEL` e a exclusão física condicional como dois passos textualmente sequenciais sobre o mesmo
critério (`EATIVO="S"`), ambíguo lido literalmente (o passo de exclusão não encontraria mais nada
ativo depois do passo anterior já ter desativado tudo). Esta reescrita implementa a **regra de
negócio documentada** diretamente — histórico de preço em `FTABCEL` decide entre soft-deactivate
(com histórico) e hard-delete (sem histórico) — em vez de replicar a sequência de passos ambígua.

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- Dentro de 08b: `ProcessaRajadaGravarPreco`/`fGravaPreco` (gravação de preço via tela/rajada/
  agendamento) — depende de tabelas auxiliares não modeladas (`JTABFOR` histórico de preço
  sugerido, `FTABRETER` auditoria de retenção, `GravaValorMinimoCentral` externa) e do ajuste
  iterativo de convergência de preço entre UFs distintas (até 3 tentativas); a parte 1 de
  `gertb_mp.prg` (criação de cabeçalho `FCADTAB` das sub-tabelas 75/76/77 via `CriaReg()` —
  `FCADTAB` não é modelada nesta reescrita, só `FTABPR`); o caso especial de conjunto com rateio
  desativado em `GravaNovoPrecoEtiqueta()`; a replicação para a tabela auxiliar de PAF-ECF; e o
  passo (b) de `confmatpr.prg` (cópia para `BNUM=92,BFILIAL=71/63`, um segundo eixo de replicação
  que a própria Fase 2 marca como possivelmente redundante com o passo (c) já implementado — ver
  decisão de design no README). A lista de tabelas replicadas (`71/58/FI/PS`) permanece hardcoded
  como no legado, não extraída para configuração (achado 🔴 pendente, ver decisão de design). O
  parsing dos arquivos-texto de importação (`cad_plano_celular_*.txt`/
  `precos_celular_*.txt`) e o path de rede hardcoded (`/home4/samba/remoto/m1/...`) também não são
  portados — `ImportacaoPlanoCelularService`/`ImportacaoPrecoCelularService` assumem que a linha já
  chegou estruturada. O decremento de saldo de rebate em si (`DadosNfCel`, faturamento de venda de
  celular) também não é portado — só o gatilho de desativação a partir do saldo já esgotado.
- Dentro de 08c: a validação de CT-e contra `FR_CTE`/`FR_CTE_NF`/`E_NF_NFE`, o bloqueio PPM767 de
  CNPJ do tomador divergente, a geração real do título em `TCTP` e a contabilização
  (`pegaid("TCHAVESAP")`/`CONTAB_PRE`/`contabiliza` — exigiria um módulo de contas a pagar/
  contabilidade não modelado nesta reescrita), a sincronização com romaneio (`TFRETROM`), o
  registro de Livro Fiscal (`Reg_NF_Ent_LF`), as demais opções do menu `TRANS1` (automática,
  fatura de carreteiros, entrada automática, integração TMS — `trans1_2` a `trans1_5`), o "frete
  contábil" segregado por IFRS 15 (`CalcFret_IFRS15`, mesma fórmula do frete cobrado do cliente mas
  gatilho e campos próprios), a agregação de itens de "conjunto"/kit e o rateio proporcional para
  pedidos de revenda no cálculo do frete cobrado do cliente por item, o prompt de múltiplas
  remessas, e `gi_rel_os.prg` (extração de agenda de instalação de serviço GI — tema distinto, sem
  relação real com cálculo de frete apesar do nome do documento de origem)
- `SNOP` (Natureza de Operação) e `CALENDARIO`/`EVENTO_DT` (calendário de coleta/entrega) — a
  Fase 2 não encontrou nenhuma tela de manutenção nem nenhum consumidor de regra de negócio para
  nenhuma das duas tabelas; não há comportamento ativo confirmado para portar (ver decisão de
  design no README)
- A lista completa de ~30 tipos de movimento e seus sufixos de `Retorna_CfOP()` — a tabela
  `SufixoCfop` fica vazia até ser populada com os dados reais de produção
- `congela.prg` (travamento de spool de impressão de NF) — a Fase 2 confirmou que a rotina está
  **desativada em produção** (código morto: `Myalert("Rotina Desativada"); break` logo na
  segunda linha executável) — não há comportamento ativo para portar
- Pool `FREMCONT` (números de documento interno reservados para filiais CD) — overflow de
  `DOCINT` sempre aborta aqui, independentemente da filial
- Rotação de letra-prefixo do código de cliente (`PLETRAP`/`PLETRAS`) e reaproveitamento de
  números de pedido (`pedido_vago`)

## Módulo Integrações Externas/RH/Diversos

Oitavo módulo do pipeline. Baseado em
[`docs-claude/business-rules/10-integracoes-rh-diversos-indice.md`](../docs-claude/business-rules/10-integracoes-rh-diversos-indice.md)
(+ 10a, 10b) — a Fase 2 descreve este como "o domínio mais heterogêneo": um agrupamento de
sub-temas pequenos e independentes (Assistência Técnica/RMA, Controle de ICMS-ST/NFS-e/PIS-COFINS/
Consignação, CRM/Normativos, RH). Esta versão cobre o núcleo da Assistência Técnica (10a — máquina
de estados da ficha técnica), três das quatro partes de 10b (a cascata de PIS/COFINS na entrada
`PISCOENT`, o controle de recolhimento de ICMS-ST `STCONTROLE`, e o núcleo de negócio da
importação de retorno de RPS/NFS-e `NFEIMPORTA`), o fluxo de aprovação de Circulares/Boletins
Normativos (10c, `CARQNORMA`), o motor de filtro de extração de dados de marketing/CRM (10c,
`EXTPESQ`) e o saldo de estoque de terceiros/consignação (10b, `ETERCMOV`/`ETERC`, fechando as
quatro partes de 10b) e a campanha de marketing vinculada a certificado de garantia (10c,
`EDADOSINP`), o extrato de pontos de campanha do vendedor (10d, `RHVEND` — Match Point/Sony/
Clube), o controle de ponto eletrônico/TAC (10d, `RHPONTO`/`RHLIBTAC`, fechando as duas partes de
10d) e o restante de 10c: cadastro/resolução de fabricante (`EFABRIC`), validação de operadora e
markdown de comissão de celular (`FOPECEL`), reserva/cancelamento de objeto postal (`FCORREIO`) e
contagem de ocorrências de arquivo EDI-Frete (`CTRLARQM`/`CTRLARQD`) — **fechando por completo o
sub-tema 10c** — e o ciclo de vida de Devolução de Compra ao Fornecedor (10a, `PDEVCOMP`/
`PDEVCOMPITENS`/`PDEVFICHAT`: criação do pedido, reserva técnica de estoque nunca liberada por
expiração de tempo, fechamento com arquivamento da(s) ficha(s) vinculada(s)). A ficha física WMS
fica fora, ver abaixo.

**Implementado:**
- `FichaTecnica` (EATEC/EATEC_R, unificadas numa única tabela com flag `arquivada`) e `LogFicha`
  (EATEC_LOG) — máquina de estados com 11 valores de status e 25 códigos de evento
- `GeraLogAtService` — motor único de transição de estado, equivalente a `GeraLogAT()`: **toda**
  mudança de status desta reescrita passa por aqui, nunca escrita direto na ficha
- `CriacaoFichaService` — criação com as duas validações centrais comuns a todos os pontos de
  entrada do legado: duplicidade de série (ativa ou arquivada) e filtro anti-fraude de série
  "fake" (`valida_char()`)
- `TriagemService` — triagem/retriagem, preservando a nomenclatura enganosa documentada na Fase 2
  (campos "sem sufixo" sempre têm a classificação mais recente) e a restrição de classe única para
  fichas com doação SAC
- `OrcamentoAtService` — lançamento e aprovação de orçamento de conserto
- `ArquivamentoFichaService` — arquivamento e recuperação (`RecuperarFicha`/`volta_status_eatec`)
- API REST: criação, consulta (com histórico completo de log), triagem, orçamento, arquivamento e
  recuperação de ficha
- `CriacaoPedidoDevolucaoCompraService` — cabeçalho e itens de `PDEVCOMP`/`PDEVCOMPITENS`,
  equivalente ao ramo `lPed_dev_compra` de `emiss_nfcompl()`, recebendo os valores fiscais já
  calculados por quem chama (ver decisão de design abaixo)
- `ReservaTecnicaDevolucaoCompraService` — reserva de estoque `"PDC_"+pedido` que nunca expira por
  tempo, só quando o `PDEVCOMP` correspondente deixa de existir, equivalente à exceção de
  `res_tecn.prg:433-444,549-560`
- `FechamentoPedidoDevolucaoCompraService` — conversão do pedido em NF final e arquivamento da(s)
  ficha(s) vinculada(s) (via o antigo `SFICHATEC` único ou via `PDEVFICHAT`, com a mesma
  precedência do legado), equivalente a `Detalhes_Pedido_devolucao_compras()`
- API REST: criação de pedido, vínculo de ficha técnica, fechamento
- `PisCofinsEntradaService` — cascata de 8 níveis de fallback (exato vs. curinga `"TT"` para
  linha/produto/tipo de movimento, CFOP e Suframa sempre exatos) para determinar CST/alíquota de
  PIS/COFINS na entrada, equivalente a `RetCST_PIS_COFINS_Entradas()`, incluindo a reclassificação
  pós-cascata para devolução em filiais Bloco K
- API REST: determinação de PIS/COFINS, cadastro de regra `PISCOENT`
- `ControleIcmsStService` — ciclo de vida do controle de recolhimento de ICMS-ST a partir da
  confirmação de pagamento (criação só quando marcado como pago, travamento contra reescrita após
  contabilização, geração de GARE, contabilização), equivalente ao fluxo de confirmação de
  `relst.prg`
- API REST: confirmação de recolhimento, importação em lote como pago, geração de GARE,
  contabilização de ICMS-ST
- `ImportacaoRpsService` — processamento de uma linha de detalhe do arquivo de retorno de RPS/
  NFS-e (localização de RPS/inscrição municipal, decisão de gravar número de NFS-e válido vs.
  cancelamento), equivalente a `NFEImportaSaoPaulo()` e demais prefeituras
- `NfseContabilizacaoService` — decide contabilização (incluindo AVP de cartão POSA) e a
  transição de status pós-importação, equivalente a `NFEContabiliza()`
- API REST: processamento de linha de RPS, avaliação de contabilização
- `NormaInterna`/`SlotAprovador` (CNORMA/BNORMA unificadas) e `AprovacaoNormaService` — fluxo de
  aprovação em 4 estágios (Elaborada → Enviada p/ Excelência Operacional → Aguardando Aprovadores
  Técnicos → Aprovada), equivalente às rotinas `rg_1` a `rg_11`
- API REST: criação de norma, envio para Excelência Operacional, encaminhamento a aprovadores,
  voto, reabertura para nova edição, atualização de datas de vigência/divulgação
- `FiltroExtracaoService` — motor de decisão "incluir ou descartar" de extração de pesquisas de
  marketing/CRM (`EXTPESQ`), equivalente ao núcleo repetido em `extdados.prg`
- API REST: avaliação de filtro de extração
- `SaldoTerceiroService` — saldo de estoque de terceiros/consignação, tratado como **projeção
  sempre recalculável** a partir dos movimentos (`ETERCMOV`), não como estado gravado por
  incremento — a própria Fase 2 recomenda esse desenho para `ETERC`. Inclui a inversão de sinal
  `VES` vs. `ECADMOV->TFUNC` (achado confirmado por leitura direta do código de gravação)
- API REST: recálculo de saldo de terceiros, inversão de VES
- `CampanhaGarantia`/`CampanhaGarantiaService` — campanha de marketing vinculada a certificado de
  garantia/serviço estendido, equivalente a `GravaGY()` e `sCheckVigencia()`, com a correção de
  nomenclatura do campo `MNSU` (na verdade o certificado de garantia, não um NSU de pagamento)
- API REST: registro de campanha, consulta por certificado, expiração automática por vigência
- `SaldoPontosVendedor`/`PontosVendedorService` — extrato de pontos de campanha do vendedor
  (`RHVEND`), com lançamento manual de ganho e um único método de débito sempre validado contra
  saldo disponível, equivalente ao lançamento de `gan_abce.prg` e à unificação dos dois caminhos
  de débito de `gan_23f.prg`/`AtuMatchPoint`
- API REST: consulta de saldo, lançamento de ganho, baixa manual, débito
- `SujeitoTacService`/`AcessoTacService` — precedência filial→funcionário→cargo para decidir se um
  funcionário está sujeito ao controle de ponto, e o gate de acesso completo (sujeição →
  afastamento com prioridade → consistência de marcações), equivalentes a
  `TAC_Funcionario_Sujeito`/`TAC_Sistema_Liberado`
- `ImportacaoMarcacaoService` — núcleo de `TAC_ImportarPonto`: ignora chave exata já existente,
  marca `descartada` dentro da janela de proximidade configurável (sem nunca rejeitar a marcação),
  processa exclusão por chave exata
- `ConsistenciaPontoService` — `TAC_PontoOK`: checagem par/ímpar de marcações (replicada
  literalmente, ver correção deliberada abaixo), intervalo mínimo de almoço, cálculo de jornada
  (incluindo tempo corrido sem marcação de saída), autoliberação de hora extra dentro da janela de
  tolerância, exigência de liberação `HEX` fora dela
- `LiberacaoHeService` — liberação de hora extra (autoliberação e liberação por gerente), com
  trilha de auditoria (`LogLiberacaoHe`)
- `ExpurgoMarcacaoService` — expurgo físico de marcações com mais de 30 dias, equivalente a
  `TAC_LimparMarcacoes`
- API REST: verificação de acesso, importação de marcação, autoliberação e liberação de hora
  extra por gerente, expurgo de marcações antigas
- `ResolucaoFabricanteService` — resolve o nome do fabricante pelos 2 primeiros caracteres do
  código do produto, equivalente ao padrão repetido em `edi.prg`
- `OperadoraCelularService` — validação de operadora na importação de vendas de celular e cálculo
  único de markdown de comissão pós-pago, equivalente a `FOPECEL->(DbSeek(...))`/`lib_m1.prg`
- `CadastroObjetoPostalService`/`ReservaObjetoPostalService`/`CancelamentoObjetoPostalService` —
  pré-cadastro, reserva do objeto postal disponível mais antigo para um romaneio (com reversão
  atômica em falha) e cancelamento de vínculo, equivalentes ao bloco "Ajustes Romaneio" de
  `gan_23f.prg` e à opção de cancelamento de `gan_1.prg`
- `ContagemOcorrenciaService` — conta arquivos de ocorrência EDI-Frete distintos por NF, filtrando
  filial habilitada e códigos de evento não confirmatórios, equivalente a `F_ContaArqOcorrent`
- API REST: resolução de fabricante, validação/markdown de operadora, cadastro/reserva/
  cancelamento de objeto postal, contagem de ocorrências EDI-Frete por NF

**Correção deliberada em relação ao legado (achado 🟡 da Fase 2, §7.2)**: o legado tem cinco
caminhos de código independentes que arquivam uma ficha, e um deles (saída física da rua D via
WMS, ramo Oracle) **não chama `GeraLogAt()`** — fichas fechadas por esse gatilho não deixam
evento no log. Como esta reescrita centraliza toda escrita de log em `GeraLogAtService`, e
`ArquivamentoFichaService#arquivar` é o único ponto de entrada para arquivar uma ficha (chamado
igualmente por qualquer caminho), essa lacuna é estruturalmente impossível de reproduzir aqui.

**Correções deliberadas dos 5 bugs confirmados no fluxo de aprovação de normativo (Fase 2, §8.4)**
— `AprovacaoNormaService`:
- **Bug A** (voto pendente de um aprovador posterior mascarava uma reprovação já registrada) —
  o recálculo agora é definitivo assim que encontra uma reprovação, não continua a varredura.
- **Bug B** (mensagem de reprovação sempre citava "Circular Normativa", mesmo para Boletim) —
  corrigido estruturalmente unificando `CNORMA`/`BNORMA` numa única tabela com discriminador
  `TipoNorma`, cujo texto é a única fonte da mensagem.
- **Bug C** (reabrir para nova edição só zerava os aprovadores 1-5, não 6-7) — corrigido
  estruturalmente modelando os 7 slots como lista, não campos discretos; reabrir limpa a lista
  inteira.
- **Bug D** (a nova data de vigência era comparada contra a data antiga de divulgação, não contra
  a antiga de vigência) — cada data agora é comparada contra seu próprio valor anterior.
- **Bug E** / achado #11 (aprovador de Excelência Operacional e a trava de edição de datas
  hardcoded para o login `"ORLANDO"`) — substituído por um parâmetro de papel/grupo, mesmo padrão
  já usado em `AprovacaoTrocaService` (módulo Trocas).

**Correções deliberadas de 5 dos 8 bugs confirmados no motor de extração `EXTPESQ` (Fase 2, §1.2/
§1.3)** — `FiltroExtracaoService`:
- **Bug 1** (canal "U"/Automação nunca selecionável na tela, vendas descartadas silenciosamente)
  — corrigido pelo desenho do enum `CanalVenda`, que inclui `AUTOMACAO` como valor normal.
- **Bug 2** (lógica invertida do filtro "Pesquisas Anteriores" com ação "Listar") — a condição
  de descarte agora é a oposta da de "Não Listar", não a mesma.
- **Bug 3** (`FVF`/considerar venda futura ignorado nos tipos de Notas de Expedição) — checagem
  única, sem ramificação por tipo de extração.
- **Bug 5** (filtro "Pesquisas Anteriores" configurável na tela mas ignorado nos tipos Lista de
  Casamento/Ocorrências CRM) — corrigido estruturalmente: não há branch por tipo de extração no
  motor de filtro.
- **Bug 6** (log de descarte ausente no passe extra de serviços do tipo F) — todo descarte deste
  motor sempre retorna um motivo, por construção.
- **Bug 4** (posicionamento residual de cursor `FRSAID` ao gravar `DTENTREGA`) é um bug de acesso
  a dados físico — evitado por construção, já que o registro candidato é montado por quem chama a
  partir de uma consulta já resolvida, nunca de um cursor físico reposicionável. Bugs 7 e 8 (rótulo
  de tela genérico, exclusão de tipo de pesquisa sem checar vínculo em `EXTPESQ`) não foram
  portados — a Fase 2 já os classifica como de baixo risco/impacto de UX.

**Correção estrutural deliberada em `SaldoTerceiroService` (fecha a última parte de 10b,
`ETERCMOV`)**: o legado mantém `ETERC` como saldo incrementalmente atualizado por dois caminhos
independentes (`conf_terc.prg` em lote, e `canc_dev.prg` no cancelamento interativo), com um
achado 🔴 da Fase 2 de possível cálculo incorreto de `RVAL` no cancelamento em ambiente Oracle
(mistura de acesso a `hReg`/`etercmov->` que pode reposicionar o cursor errado durante um
`UPDATE`). Esta reescrita segue a recomendação da própria Fase 2 de tratar o saldo como projeção
sempre recalculável a partir dos movimentos — não há incremento/decremento a aplicar sobre um
valor já persistido, então essa classe de bug não pode ocorrer aqui por construção.

**Correção estrutural deliberada em `PontosVendedorService` (10d, achado 🔴 da Fase 2, §2.5, ponto
de validação humana #6)**: o legado tem dois caminhos de código independentes que debitam
`HPUSADO` — Caminho A (`gan_23f.prg:27162-27187`, disparado ao imprimir a NF), que checa saldo mas
tem uma via de "sobra" para `HPUS_NATAL` que na prática não impede saldo negativo (já que
`HPGNATAL` nunca é gravado por código ativo); e Caminho B (`AtuMatchPoint`,
`caixa_lib.prg:19880-19912`, disparado no fechamento do pedido), que **não valida saldo algum**.
Esta reescrita substitui os dois por um único método, `debitarPontos`, que sempre valida saldo
suficiente antes de debitar — não há mais um caminho "sem gate" coexistindo com um "com gate".

**Replicação literal não corrigida em `ConsistenciaPontoService` (10d, ponto de validação humana #3
da Fase 2)**: o legado testa `mod(len(aMarcacao),2)=0` para decidir o bloqueio "Marcacao de
entrada/retorno nao localizada" — o comentário e a mensagem de tela sugerem que a intenção é
bloquear quando a contagem de marcações do dia é **ímpar**, mas a expressão como está no código
bloqueia quando é **par**. A própria Fase 2 não conseguiu confirmar qual dos dois é o comportamento
correto sem um ambiente de teste real. Ao contrário dos casos anteriores desta reescrita, aqui **não
foi aplicada nenhuma correção**: o código replica a expressão tal como está (bloqueia contagem par),
porque "corrigir" sem confirmação fabricaria um comportamento nunca validado — ver decisão de design
abaixo.

**Correção estrutural deliberada em `ReservaObjetoPostalService` (10c, achado 🔴 da Fase 2)**: o
legado reverte todas as reservas de um romaneio quando qualquer NF fica sem objeto disponível, mas
no caminho Oracle a reversão é feita em dois `Query()`/`commit()` separados (um `DELETE` seguido de
um `UPDATE`), sem transação atômica entre eles — uma falha no meio pode deixar o romaneio
parcialmente revertido. Esta reescrita executa a reserva inteira dentro de uma única transação
(`@Transactional`), tornando essa classe de bug estruturalmente impossível.

**Correção estrutural deliberada em `OperadoraCelularService` (10c)**: o cálculo de markdown de
comissão pós-pago (`Round(FOPECEL->fmrgpos/100, 4)`) está duplicado literalmente em 5 pontos
independentes de `lib_m1.prg` — um risco de inconsistência confirmado pela Fase 2 caso a regra
precise mudar. Consolidado num único método, `calcularMarkdownPosPago`.

**Decisão de design em `PedidoDevolucaoCompra` (10a)**: o motor de cálculo fiscal
(ICMS/ICMS-ST/IPI/PIS/COFINS) embutido na função monolítica `emiss_nfcompl()` (~4150 linhas,
dezenas de tipos de documento) não é modelado nesta reescrita — mesma razão pela qual Fiscal Saída
foi integralmente adiada (ver README geral). Em vez de bloquear todo o fluxo de Devolução de
Compra por causa disso, os valores fiscais são recebidos já calculados
(`ContextoFiscalDevolucaoCompra`), tornando o ciclo de vida do pedido (criação, reserva técnica,
fechamento/arquivamento de ficha) portável de forma independente do cálculo fiscal em si.

**Correção estrutural deliberada em `ReservaTecnicaDevolucaoCompraService` (10a)**: o motor
genérico de reservas (`ReservaEstoqueService`, módulo Estoque) já simplifica as ~10 regras de
expiração do legado para uma única política configurável por tempo — mas essa política nunca
deveria valer para a reserva técnica de um PDC, que no legado **nunca** expira por tempo, só é
liberada quando o `PDEVCOMP` correspondente deixa de existir (`res_tecn.prg`, comentário
`"Nunca derrubar a reserva tecnica de um PDC"`). Este serviço nunca aciona a liberação por
expiração genérica para reservas `"PDC_"` — usa `liberarSemPedidoCorrespondente()` no lugar.

**Correção estrutural deliberada em `OcorrenciaArquivoFrete` (10c, `CTRLARQD`)**: o legado grava o
detalhe da ocorrência (`DETALHE`) como uma string posicional decodificada por substring toda vez
que é lida — fonte clássica de bug silencioso se o layout mudar. Esta reescrita grava os campos já
decodificados (`cdFilial`/`numeroNf`/`serie`) diretamente, e a deduplicação de chaves de arquivo
(equivalente ao array auxiliar `aBugs` do legado) é estrutural via `Set`, sem precisar de um
mecanismo de contorno.

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- Dentro de Devolução de Compra ao Fornecedor: o motor de cálculo fiscal de `emiss_nfcompl()` em
  si (ver decisão de design acima); a alimentação da tabela de relatório `FDEVFOR` a partir de
  `PDEVFOR` (relatório pré-calculado, já fora do escopo do próprio levantamento da Fase 2); e
  `imprime_pdc.prg`/`ajusta_nfe_tz.prg` (impressão do PDC e ajuste de timezone/dados fiscais, não
  lidos em profundidade pela Fase 2)
- Ficha de triagem física WMS (`EFICHATR`) e o vínculo automático produto+série↔ficha na saída da
  rua D
- Os caminhos de criação automática de ficha via checklist de troca (`ass_tec()`) que dependem do
  módulo Trocas — herança de doação, cálculo de custo líquido de troca
- Dentro de 10b: os **parsers de layout posicional por prefeitura** (São Paulo/Barueri/Rio de
  Janeiro/Taboão da Serra/Votorantim — `NFEValidaImporta*()`, checksums de arquivo) não são
  portados; `ImportacaoRpsService` assume que a linha já foi extraída do arquivo por quem chama.
  O levantamento de pendências de ST (varredura de `ERENT`/`ERECOMP`) não é portado —
  `ControleIcmsStService` cobre só o ciclo de vida a partir da confirmação de pagamento. Dentro de
  `ETERCMOV`: o job batch `conf_terc.prg` (varredura de `FRSAID`/`ERENT`/`ERECOMP` para
  construir a lista de movimentos) e a deduplicação de movimentos sujos (`aBugs`) não são
  portados — `SaldoTerceiroService` assume que a lista de movimentos já foi montada e
  deduplicada por quem chama.
- Dentro de 10c: os fluxos completos de `EXTPESQ` (cadastro/agendamento da extração,
  consolidação por valor mínimo, geração de CSV por fonte de dados real — `FiltroExtracaoService`
  cobre só o motor de decisão de filtro). Dentro de `FCORREIO`: a geração do arquivo de etiqueta
  (layout posicional) e a integração de status/rastreamento com o portal dos Correios
  (`internet.prg`/`libintegra.prg`/`send_status_web*.prg`, cujo ponto exato de gravação a própria
  Fase 2 não confirmou linha a linha) e o relatório de auditoria de divergência de valor declarado
  (`gan_1.prg:42972-43000`, consulta somente-leitura). Dentro de `CTRLARQM`/`CTRLARQD`: a
  reconciliação de reprocessamento do painel (`F_BuscaMovNotFis`, que mistura "anotação
  retroativa" com "novo evento" de um jeito que a própria Fase 2 marcou como exigindo validação
  humana) e o painel de visualização (`painel_ocorren.prg`) não são portados — só o núcleo de
  contagem (`F_ContaArqOcorrent`) foi coberto. Dentro de `EDADOSINP`: o
  corpo de `RateioCredito()` (cálculo pro-rata do crédito de devolução) não foi lido pela Fase 2
  — não implementado para não fabricar uma fórmula sem fonte confirmada — e a geração do arquivo
  de envio à Inter Partner (`GeraArquivo()`) também não é portada. `LOG_CLI` tem o
  gatilho de bloqueio/desbloqueio implementado no módulo **Cadastros**
  (`LogAlteracaoClienteService`, ver acima) — mudança de status de Pessoa Jurídica e
  sincronização de Lista de Casamento (os outros dois gatilhos que geravam log no legado) ainda
  não estão portados. A "divulgação" de uma norma aprovada (`CDIVULGA`, texto livre sem
  estrutura) também não é modelada.
- Dentro de TAC/ponto eletrônico: o parsing do layout posicional dos arquivos `pt*.txt`/
  `tac_cadcargo*.txt`/`tac_afastamentos*.txt` (`ImportacaoMarcacaoService` assume que a linha já
  chegou estruturada, mesmo padrão de `ImportacaoRpsService`); a gate global de habilitação por
  régua (`_rh_tac`/`TAC_Habilitada`) e sua tela de configuração (`TAC_Config_Geral`); o CRUD
  completo de `RHCADCARGO`/`RHCFGTAC` (só o subconjunto de campos usados na validação foi
  modelado); as telas de consulta/dashboard (`monitor_tac`/`simulador_tac`) e o ajuste manual de
  marcação (`TAC_VerPonto`); a importação de cargos/afastamentos em lote a partir de arquivo
  (`TAC_ImportarCargos`/`TAC_ImportarAfastamentos`)
- `RHVENDED` (vigência de vendedor/linha/tabela) e a apuração automática de pontos — `mpoint.prg`
  está morto desde 2007 (`quit` logo na entrada) e seu sucessor `campanha_apur.prg` grava em
  `FVENDPTS`, não em `RHVEND` (desconexão documentada, ver decisão de design abaixo); nenhum dos
  dois é portado nesta versão
- Rotinas administrativas sem trilha de auditoria (`edita_serie_ficha()`, `deleta_ficha_aprov()`,
  inserção manual livre em `EATEC_LOG`) — a Fase 2 marcou como achado de compliance, não como
  comportamento a replicar

## Módulo Lista de Casamento

Nono e último módulo do pipeline. Baseado em
[`docs-claude/business-rules/11-lista-casamento-indice.md`](../docs-claude/business-rules/11-lista-casamento-indice.md)
(+ 11a, 11b, 11c) — com este módulo, os 12 de 12 domínios de dados mapeados na Fase 1 têm alguma
cobertura de Fase 3. Esta versão cobre o núcleo do ciclo de vida (11a: cadastro de lista,
autorização de faturamento de item, bloqueio/desbloqueio), a fila outbox de status de AF e o fluxo
inverso de captura do site (11b), e o workflow de aprovação da Ficha de Homologação de Produto e a
resolução de Código de Barras (11c).

**Implementado (11a — Ciclo de Vida):**
- `ListaCasamento`/`ItemListaCasamento` (`LSTCOBS`/`LSTCASAM`) — cabeçalho e item, com `NTAB="LC"`
  modelado como marca permanente do item (não um placeholder substituído na compra, achado que
  refuta a hipótese da Fase 1)
- `CriacaoListaCasamentoService` — validações de `CadNovaLst()`: CPF do noivo ≠ CPF da noiva, uma
  lista aberta por CPF (checado para os dois lados do casal), data do casamento estritamente
  futura e dentro do limite configurável (`_DIAS_CADLC`), data de encerramento sempre
  `data do casamento + 10 dias`
- `AutorizacaoFaturamentoService` — equivalente a `lstPodeAFDEV()`: item já retirado bloqueia
  definitivamente; item com AF já confirmada não bloqueia, apenas sinaliza necessidade de
  confirmação de substituição (mesmo comportamento "sem trava real" do legado); regras de
  devolução (filial desativada, entrega já autorizada redireciona a Trocas, exigência de NF
  aprovada pela SEFAZ/contingência)
- `EfetivacaoAfService` — equivalente a `EfetivarAF()`: bloqueio por indisponibilidade de
  Entrega/Instala ou de pack (com mensagem específica para produto fora de linha), gravação de
  `NAVULSO=true` sempre (replicando o achado da Fase 2 de que esse campo não distingue os
  caminhos, apesar do nome) e `NFAZ_RB=true` na efetivação, cancelamento pelos noivos via site
- `BloqueioListaService` — equivalente a `LC_BLOQUEIO()`: motivo obrigatório, log em
  `LogBloqueioLista` (`LSTLOG`), espelho local (`bloqueada`/`situacao`) só gravado **depois** da
  confirmação remota no serviço externo de Gestão de Créditos
- `GestaoCreditosClient` — porta para o microsserviço externo de Gestão de Créditos ("GC"), fonte
  de verdade real para saldo/bloqueio/extrato (achado 🔴 da Fase 2, §1) — **sem implementação
  nesta versão** (protocolo de mensageria fora do código-fonte lido); por isso é recebida por
  parâmetro nos serviços que a usam, não injetada via Spring, evitando quebrar o carregamento do
  contexto da aplicação sem um bean real
- API REST: validação de cadastro de lista, validação/efetivação/cancelamento de AF, validação de
  devolução

**Implementado (11b — Integração com o Site: Fila LSTSTATUS e Fluxo CapturaAF):**
- `RegistroStatusAf`/`StatusEventoAf` (`LSTSTATUS`) — os 9 códigos de status encontrados em
  `GravaStatusAF()` (`"1"` a `"11"`), replicados sem omitir nenhum apesar de a própria Fase 2
  apontar 4 deles como candidatos a descarte desde 2019 (ver decisão de design abaixo)
- `GravaStatusAfService` — equivalente a `GravaStatusAF()`: grava o evento a partir do item/lista
  recebidos explicitamente por parâmetro, eliminando por construção o anti-padrão do legado de ler
  um alias "posicionado" sem validação
- `EnvioStatusAfService` — equivalente a `GeraStatusAF()`: drena a fila chamando
  `SiteAfWebServiceClient` (porta sem implementação, ver abaixo); só marca `enviado=true` após
  confirmação real de sucesso (correção deliberada, ver abaixo)
- `ExpurgoStatusAfService` — expurgo por idade que só atinge registros já enviados (correção
  deliberada, ver abaixo)
- `CapturaAfService` — equivalente aos passos 4-5 de `CapturaAF()`: replica literalmente a ordem
  das três condições de bloqueio (nota devolvida > remessa ativa > falta de estoque), a última
  forçando `cOrigem="E"` (cancelamento pelos noivos) independente da origem original da solicitação
- `SiteAfWebServiceClient`/`VerificacaoEstoqueAfClient` — portas para o envio SOAP
  (`SendWebService()`) e para `Verifica_estoque_AF()`; **sem implementação nesta versão**
  (endpoint hardcoded no legado e resolução de estoque cross-CD fora do código lido pela Fase 2),
  recebidas por parâmetro como `GestaoCreditosClient`
- API REST: consulta de pendentes da fila, registro manual de evento de status

**Implementado (11c — Ficha de Homologação de Produto e Código de Barras):**
- `AprovacaoFichaHomologacaoService` — as quatro aprovações (Comercial/Cadastro/Financeira/
  Contábil) de `est1_2()` (`xmn==6`), incluindo a regra de que a aprovação Contábil só é
  obrigatória quando o produto é elegível ao incentivo fiscal "MP do Bem"; autorização por
  papel/grupo em vez da lista de logins hardcoded do legado (ver correção deliberada abaixo);
  `FichaHomologacao#prontaParaEfetivacao()` replica o gate de vendibilidade de `ganlib6.prg:5377`
- `CubagemService` — hierarquia de fallback consistente entre `apura_cub_estoque.prg`/`checkcub.prg`:
  dimensão física de `MAT` tem prioridade, `EFHPROD->HCUB2` só é usado quando a dimensão física é
  exatamente zero
- `ResolucaoEanService` — equivalente a `Retorna_EAN()`: resolve `CODBAR` (comercial) vs. `CBARRA`
  (original do fabricante) conforme reetiquetagem (`CREETIQ`) e contexto (EDI de pedido de compra
  usa sempre o original)
- `CadastroRegistroCodigoBarrasService` — equivalente a `cadcodbar()`: bloqueio total sob MDM,
  três checagens de unicidade independentes (produto/EAN/EAN Fast Shop), precedência de
  `CODBARFS` sobre `CODBAR` quando divergem, geração de EAN interno reaproveitando o algoritmo
  correto já corrigido em `CodigoBarrasService` (módulo Catálogo)
- API REST: aprovação de ficha, cadastro de código de barras, resolução de EAN

**Correções deliberadas em relação ao legado:**
- Esta reescrita **não** recalcula saldo/crédito da lista localmente a partir da soma dos itens —
  `ListaCasamento` não tem nenhum campo de saldo. A Fase 2 confirma que `LSTCASAM` deixou de ser a
  fonte de verdade para essa pergunta de negócio há tempo (arquitetura de duas camadas, GC como
  serviço externo); modelar um cálculo local reproduziria uma arquitetura já abandonada em
  produção.
- `AprovacaoFichaHomologacaoService` usa exclusivamente autorização por papel/grupo (resolvida por
  quem chama) — nunca a lista de logins hardcoded do legado (`"MARIE_"`,
  `"MARIE_JULIO_MILTONS_TAKASHI_"`), apesar de essa mesma limpeza já ter sido tentada e deixada
  incompleta no próprio código-fonte (comentário `SR9226138`).
- `CadastroRegistroCodigoBarrasService#gerarEanFastShop` reaproveita `CodigoBarrasService` do
  módulo Catálogo (já corrigida numa sessão anterior): o legado usa `digean()`, uma função com bug
  de checksum documentado no próprio comentário do autor ("a funcao DIGEAN esta errada!"), tanto
  para gerar quanto para validar o EAN interno — nunca `digean2()`, a versão corrigida que existe
  ao lado. Esta reescrita nunca replica `digean()`.
- `RegistroStatusAf#enviado` (11b) só é marcado `true` após confirmação real de sucesso do envio —
  o legado marca `ENVIADO='S'` incondicionalmente (achado 🔴 da Fase 2, §2.4), mesmo em falha de
  rede/timeout, descartando o retorno de `GeraXML()`.
- `EnvioStatusAfService` (11b) implementa retry real dentro da própria fila
  (`tentativasEnvio`/`dataUltimaTentativa`) — o legado delega retry a `pend_gan`, mas esse
  mecanismo é explicitamente desativado para este tipo de XML (`"AUTO_FAT"`) por
  `monitorlc.prg:1427-1432`, que descarta as pendências em vez de reprocessá-las (achado 🔴 da Fase
  2, §2.5).
- `ExpurgoStatusAfService` (11b) só expurga por idade registros já enviados — o legado apaga por
  idade independentemente do status de envio (achado 🔴 da Fase 2, §2.6), perdendo eventos falhos
  silenciosamente em até 30 dias.

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- Dentro de 11c: as três rotinas de expurgo divergentes de ficha não aprovada (`ean_correio.prg`
  30 dias, `cpmail.prg` Etapa 06 35 dias — rótulo do código diz "10 dias", `cpmail.prg` Etapa 11 60
  dias — nenhuma das três considera `HAP_CAD`/`HAP_CON` na decisão) — a própria Fase 2 marca a
  escolha do critério "correto" como pendente de decisão de negócio, não implementada aqui para
  não fabricar uma resposta; o efeito colateral da aprovação Financeira sobre exceções de ICMS
  pendentes em `FICM_EXC` (módulo Catálogo, fora do escopo desta classe); a criação real do
  registro em `MAT`/`ECADMAT` quando a ficha fica pronta (`FichaHomologacao#prontaParaEfetivacao()`
  só expõe o gate — a integração com `Produto`, módulo Catálogo, fica para quem orquestrar os dois
  módulos); o acoplamento de `HLOGAP_F` (parsing de data por posição de caractere) com a geração
  de SPED/SAFX; a coleta física de EAN via tela interativa (`ean_coleta.prg`) e a exportação para
  o sistema de inventário (`cadean.prg`)
- Dentro de 11b: o vínculo de Serviço Vendido (`FRSERV`) a uma Lista de Casamento via `GTAB="LC"`
  (§4 da Fase 2) — pertence a um domínio de venda de serviços no PDV (garantia estendida, seguro,
  POSA) que nenhum módulo desta reescrita modela ainda, não só a Lista de Casamento; modelar
  `FRSERV` completo aqui seria escopo de um módulo próprio, não uma extensão pontual. Também fora:
  o endpoint SOAP real (host/porta/credenciais hardcoded no legado, sem tabela de parâmetros) e a
  resolução de disponibilidade cross-CD de `Verifica_estoque_AF()` — ambos exigem uma implementação
  real das portas `SiteAfWebServiceClient`/`VerificacaoEstoqueAfClient`, fora do código lido pela
  Fase 2
- `encerralst()` (rotina de encerramento manual) — a Fase 2 confirma que a função não tem chamador
  localizável **e** contém um bug de SQL (nome de coluna errado, contagem de parâmetros
  incompatível, parêntese não fechado); não portado, conforme a própria recomendação da Fase 2 de
  desenhar o fluxo de encerramento do zero a partir das regras documentadas, não do código legado
  quebrado
- `F_CriaPedidoDev()` — mecanismo antigo de devolução, com comentário do próprio autor confirmando
  que está morto (sem chamador)
- `veriflst()`/`verifprodlst()` e `ss_gan_remessa_lc.prg` (reconciliação R4/R5/D4/D5) — nenhum tem
  chamador localizável na leitura da Fase 2; a máquina de estados completa do ciclo fiscal fica de
  fora até essa reconciliação ser confirmada com o time de produção/agendamento
- O restante do encerramento "real" via "Imprime AF Total" (`acLstRemDev`) — a Fase 2 leu apenas a
  navegação e o texto de ajuda da tela, não o corpo de execução da opção
- Criação de cliente novo em `SCADGER` a partir do CPF informado no cadastro — delegado ao módulo
  Cadastros, não replicado aqui

## Módulo Fiscal Saída

Décimo módulo do pipeline, e o último do escopo original de Fase 3. Baseado em
[`docs-claude/business-rules/02-fiscal-saida-indice.md`](../docs-claude/business-rules/02-fiscal-saida-indice.md)
(+ 02a, 02b, 02c, 02d) — o próprio índice da Fase 2 descreve este como "o módulo de maior risco de
compliance fiscal documentado até agora". Esta leva cobre a resolução do bloqueador de compliance
mais citado do projeto inteiro (`IsContribuinte`), o núcleo de emissão de 02a (numeração/série de
documento e decisão de canal), praticamente todo o 02b (ICMS da operação própria, ICMS-ST,
DIFAL/Partilha EC 87/2015, PIS/COFINS — só IBS/CBS fica deliberadamente fora, ver justificativa
abaixo), o núcleo de consistência/cancelamento de 02c (as ~20 regras de bloqueio de cancelamento,
o prazo legal de 24h/168h, e a correção estrutural do achado 🔴 confirmado em produção de
dessincronização `SCANC`↔SEFAZ, `RITM0044085`) e o núcleo de decisão de 02d (NFS-e: cortesia de
Suporte Digital, alíquota de ISS unificada como fonte única — corrigindo o achado 🟡 de fallback
silencioso para 5% —, prazo de cancelamento por município, cancelamento automático por tipo de
serviço, retenção de ISS na fonte). O restante de 02c/02d (montagem/transmissão real do XML,
retorno assíncrono da SEFAZ, inutilização por faixa, ferramentas de correção de NF rejeitada,
layouts municipais de NFS-e, `emiss_nfcompl.prg`) fica para extensões futuras deste módulo — ver
"Deliberadamente fora desta primeira versão" abaixo.

**Achado que reverte um bloqueador documentado em três lugares da Fase 2**: `IsContribuinte`
(`ganlib4.prg:72015-72044`) foi citado como tendo um "marcador de conflito de merge CVS não
resolvido" em `00-cadastros-indice.md`, `01a-cliente-fornecedor-credito.md` e neste índice — os
três recomendavam não portar nenhuma regra dependente dela sem validação do time de negócio. A
leitura direta do código-fonte **atual** confirma que não há ambiguidade de comportamento: os
marcadores de merge (`=======`/`>>>>>>> 1.722`) e a assinatura de função morta (com parâmetro
`lRevenda`) são resíduo de um merge malfeito nunca limpo, mas **Harbour executa a última
declaração de uma função** — regra determinística da linguagem, não uma leitura em disputa. A
própria seção "IsContribuinte" de `01a` já havia chegado a essa conclusão por semântica de
linguagem; os documentos de nível mais alto (`00`/`02`-índice) não haviam propagado essa resolução
e continuavam tratando o ponto como bloqueador aberto. `IsContribuinteService` implementa
exatamente a função vigente (sem marcador de merge, `ganlib4.prg:72015-72044`), citada em detalhe
no Javadoc da classe. Isso **não** dispensa a validação humana dos demais riscos reais e
confirmados deste módulo (arredondamento fiscal inconsistente com rejeição SEFAZ documentada,
dessincronização `FRSAID.SCANC`, 4 cópias divergentes de `Gera_Nfe`, fallback silencioso de
alíquota de ISS) — apenas remove o `IsContribuinte` da lista de bloqueadores.

**Implementado (02a — Emissão: Numeração, Série e Decisão de Canal):**
- `IsContribuinteService` — ver achado acima; inclui a exceção hardcoded de Operador Logístico
  (DMND0001872)
- Reaproveitamento do gerador de identificadores já construído no módulo Preços/Frete/Parâmetros
  (`GeradorIdService`/`ConsultaIdService`, equivalentes a `PegaId()`/`ConsultaId()`) — os casos
  `"NOTAFISCAL"` (limite 999.998, com rotação de série) já estavam cobertos; esta extensão
  adiciona `DOCNAOFISCAL` (`STIPDOC="XF"`) e `MOVFIN_MF` (`STIPDOC="MF"`) ao enum
  `TipoDocumentoId` e os campos correspondentes a `ParametroFilial`, sem duplicar o motor de
  geração — a mesma correção estrutural já documentada naquele módulo (dual sequence-Oracle/
  contador-DBF unificado) se estende automaticamente aos novos tipos
- `SerieFiscalService` — equivalente a `GetSerie()`: seleção do campo de série por tipo de
  documento/canal (`PSERIE`/`PSERIE_DNF`/`PSERIE_MF`/`PSERIE_SAT`/`PSERIE_NFC`/`PSERIE_CT`) e o
  algoritmo de decremento de série (`"U1"→"UN"`, `"UO"→"UM"`, `"XA"→"X9"`, senão ASCII-1) —
  **não confundir** com `RotacaoSerieService` (módulo Parâmetros), que implementa o algoritmo
  **inverso** (incremento) de uma função irmã diferente (`GetNewSerie()`)
- `DecisaoCanalEmissaoService` — equivalente a `Gera_PKNota_Cx`/`DeveEmitirNFe`/`PodeEmitirCupom`:
  PJ sempre emite nota completa; CD com balcão + PF/não-contribuinte/PAF forçado força nota
  completa; Ultra Fast sem PDV fiscal força nota completa; `DeveEmitirNFe` (filial e-commerce,
  condição VL/BB, CD com entrega futura, celular pós-pago) força nota completa; ordem de
  prioridade de canal NFC-e→SAT→MFE(contingência vira NFC-e)→MFE→ECF legado; limites de valor por
  canal (R$ 10.000 configurável) com as mensagens literais do legado
- `NotaFiscalSaida` — cabeçalho de `FRSAID` (subconjunto: identidade, numeração, valores base;
  campos de tributação e status SEFAZ chegam nas próximas extensões)
- API REST: decisão de canal, verificação de contribuinte

**Implementado (02b, parte 1 — ICMS da Operação Própria):**
- `ArredondamentoFiscalService` — os três comportamentos de arredondamento fiscal que coexistem no
  legado (`Round` padrão, `MyRound` truncamento, `Round_Tx` alíquota com truncamento condicional a
  ≤0,02), replicados **separadamente** e usados exatamente onde o legado os usa em vez de
  normalizados numa política só — ver correção/decisão de design abaixo
- `AliquotaIcmsService` — equivalente a `my_aicm()`: alíquota-base por UF de origem (RJ 20%,
  BA/GO 17%, demais 18%), regra de importado interestadual (4% fixo, Resolução Senado 69/2012),
  precedência de exceção cadastrada (`FICM_EXC`) sobre alíquota interestadual cadastrada (`FICMS`)
- `FatorReducaoBaseIcmsService` — equivalente a `abc_icm()`: fator a partir do percentual `EBC`
  (`{0,100}`→1, `<100`→redução, `>100`→ampliação), produto imune zera o fator, filiais 2F/2G
  sempre fator 1, venda interestadual para não contribuinte sem exceção cadastrada zera a redução
  local
- `CalculoIcmsOperacaoPropriaService` — base/valor de ICMS por item (com a regra de incluir IPI na
  base para pessoa física/`pvh5`) e o reaproveitamento proporcional do ICMS gravado na NF original
  para devoluções (`RR`/`DV`), incluindo a regra `_DV_SEM_FRETE_NOICMS`; a redução adicional de
  ativo usado (filial Paraíba/CD 14) fica exposta à parte, não aplicada automaticamente (ver
  Javadoc)
- API REST ainda não exposta para 02b — serviços de cálculo puro, consumidos internamente por quem
  orquestrar a montagem completa do item fiscal (fora desta leva)

**Implementado (02b, parte 2 — ICMS-ST):**
- `DeterminacaoAplicabilidadeIcmsStService` — equivalente a `TemICMS_ST()`/`asubtrib()`: exceção
  cadastrada (`esubtrib>0` ou `emarg>0`) habilita, carga líquida dispensa, produto imune sempre
  dispensa
- `CalculoMvaIcmsStService` — equivalente ao núcleo de `calc_item_icmsst()`: MVA de operação
  interna (com o ajuste regional de filiais 2F/CD ES) e "MVA ajustada" interestadual (fórmula do
  Convênio ICMS 35/2011, cláusula segunda) — usa `Round` padrão, não truncamento, diferente do
  restante do bloco de ICMS-ST
- `CalculoIcmsStService` — base/valor do ICMS-ST, com o ajuste de alíquota reduzida em operação
  interestadual, a trava em zero (nunca negativo) e a zeragem total por imunidade; replica
  literalmente a dupla aplicação do fator de redução de base (na alíquota do ST **e** de novo na
  base final) já sinalizada pela Fase 2 como merecendo dupla-checagem, sem "corrigir" por suposição
- API REST ainda não exposta — mesmo motivo de 02b parte 1

**Implementado (02b, parte 3 — DIFAL/Partilha e PIS/COFINS):**
- `EhPartilhaService` — equivalente a `EhPartilha()`: as cinco condições cumulativas de
  elegibilidade (vigência de data, interestadual, não contribuinte, tipo de movimento elegível,
  não é retirada em loja NFe v4.00)
- `PercentualPartilhaIcmsService` — calendário de transição EC 87/2015 (40/60/80/100% por ano) e a
  regra "100% para destino desde 2019", tratada como caso explícito (não apenas decorrência da
  aritmética) para evitar um resíduo de arredondamento entre o valor truncado do DIFAL e o valor
  arredondado da parte de destino — ver decisão de design abaixo
- `CalculoDifalPartilhaService` — equivalente a `CalcICMSPartilha()` (versão de produção,
  `ganlib6.prg`, **não** a variante simplificada `My_CalcICMSPartilha` de `duas_calc_icmspro.prg`
  que a Fase 2 recomenda explicitamente não usar como referência), incluindo o ajuste específico
  da Bahia (FCP calculado mesmo com base zerada) e as três zeragens (produto imune, exclusão de
  partilha com `LANCAMARGEM='S'`, FCP inelegível)
- `AliquotaPisCofinsService` — alíquotas-padrão do regime não-cumulativo (PIS 1,65%/COFINS 7,6%,
  Lucro Real) e as zeragens por exceção (monofásico/ST/matéria-prima do bem, linha Car Audio)
- `BaseCalculoPisCofinsService` — as três regras de exclusão do ICMS da base de PIS/COFINS ("tese
  do século", RE 574.706/STF) que coexistem por vigência de data — a regra vigente é recebida já
  resolvida pelo chamador, ver decisão de design abaixo
- API REST ainda não exposta — mesmo motivo das partes anteriores

**Decisão de design em `PercentualPartilhaIcmsService`/`CalculoDifalPartilhaService`**: desde
2019, 100% do DIFAL vai para a UF de destino por definição — mas se essa regra fosse deixada
apenas como decorrência aritmética (`remetente = difal − destino`), um resíduo de arredondamento
entre o `DIFAL` truncado (`MyRound`) e o valor de destino arredondado (`Round`, mesma correção
`PR34375` do ICMS-ST/operação própria) poderia deixar a UF remetente com um centavo residual
positivo ou negativo em vez de exatamente zero. `partilhaIntegralParaDestino(ano)` força zero
explicitamente nesse caso, replicando a intenção do `se ano_da_NF >= 2019` do legado.

**Decisão de design em `BaseCalculoPisCofinsService`**: a Fase 2 confirma que a regra vigente
(`"0"`/`"1"`/`"2"`) é decidida por uma tabela Oracle de vigência por data
(`VIGENCIA_R_SAI_EXC_ICMS`) não lida nesta análise — **não é possível afirmar, sem consultar o
banco de produção, qual regra vale para uma data histórica específica**. Este serviço implementa
as três fórmulas fielmente, mas recebe a regra já resolvida (`RegraExclusaoIcmsBasePisCofins`),
em vez de tentar adivinhar a vigência.

**Correção/decisão de design em `ArredondamentoFiscalService` (02b)**: a Fase 2 documenta um caso
real de rejeição de NFe pela SEFAZ (`PR34375`) causado pela inconsistência entre `MyRound`
(truncamento) e `Round`/`Round_Tx` (arredondamento) dentro da mesma função de cálculo, e recomenda
**não** normalizar os três num só sem validação linha a linha — ao contrário da recomendação mais
genérica do índice do módulo ("definir uma única estratégia"), a leitura detalhada de 02b é mais
específica: manter os três comportamentos, mas explícitos e testáveis por fórmula, aplicando cada
um exatamente onde o legado o fazia. `CalculoIcmsOperacaoPropriaService` usa `truncar` (MyRound)
para toda a cadeia de ICMS, conforme a seção 11 da Fase 2 ("praticamente todo o bloco" de ICMS usa
truncamento).

**Implementado (02c — SEFAZ, Cancelamento e Monitoramento):**
- `StatusFrNfe`/`FrNfe` — o vocabulário de status confirmado (`0`-`8`) e o subconjunto de campos
  de controle de `FR_NFE` que sustentam a consistência de cancelamento
- `GravaFrNfeService` — equivalente a `GravaFR_Nfe()`, replicando a correção de bug de corrida
  **mais recente do legado** (comentário datado de 01/09/2026, não um achado antigo): reenvio
  tardio nunca sobrescreve um status já `AUTORIZADA`
- `PrazoCancelamentoService` — o prazo legal de cancelamento (168h histórico pré-28/12/2011, 24h
  padrão desde então, exceções por UF, bypass administrativo) — ver achado de compliance 🔴 não
  resolvido abaixo
- `ConsistenciaCancelamentoSaidaService` — equivalente a `Consiste_Canc_Saida()`: as ~20 condições
  bloqueantes de cancelamento de venda, na mesma ordem/curto-circuito do legado, com as mensagens
  literais originais
- `CancelamentoNotaFiscalSaidaService` — o núcleo confirmado de `Cancela_NF()` sobre o cabeçalho da
  venda (marca `SCANC`, limpa a data de saída, prepara o evento de cancelamento) — ver correção
  estrutural abaixo
- `ReconciliacaoCancelamentoOrfaoService` — detecção equivalente à de `revisor_nfe.prg`
  (`RITM0044085`) para os cenários que continuam legítimos mesmo com a correção estrutural (dados
  históricos migrados, falha externa do integrador SEFAZ após o commit local)
- API REST ainda não exposta — mesmo motivo de 02b

**Correção estrutural em `CancelamentoNotaFiscalSaidaService` (achado 🔴 confirmado em produção,
`RITM0044085`)**: o legado marca `FRSAID->SCANC` e dispara o envio do evento de cancelamento à
SEFAZ como duas operações desacopladas — a ponto de gerar, em produção, notas canceladas
localmente sem o evento correspondente em `FR_NFE`, exigindo o job `revisor_nfe.prg` para
reconciliar. A própria Fase 2 recomenda que a reescrita torne essa janela impossível em vez de
replicar "cancelar local + job de correção". `CancelamentoNotaFiscalSaidaService` atualiza a nota
e o `FrNfe` correspondente na mesma transação — a fonte da dessincronização deixa de existir por
construção. `ReconciliacaoCancelamentoOrfaoService` continua existindo como rede de segurança para
os dois cenários que a atomicidade não cobre (dados históricos já dessincronizados antes da
migração, e falha genuinamente externa do integrador depois do commit local).

**🔴 Achado de compliance não resolvido (prazo legal de cancelamento)**: `_PRAZONFECANCELA`
(prazo padrão), `_PRAZONFECANCELAEXCE` (exceções por UF) e `_PODECANLNFEHRS` (usuários que podem
cancelar fora do prazo legal) são parâmetros de sistema, não constantes — a Fase 2 exige que sejam
lidos do banco de produção antes de assumir "24h" como regra fixa, e recomenda validação explícita
com a área fiscal/jurídica sobre a legalidade do bypass administrativo antes de replicá-lo.
`PrazoCancelamentoService` implementa o mecanismo fielmente mas recebe os três parâmetros já
resolvidos — nenhuma decisão de negócio foi tomada aqui.

**Implementado (02d — NFS-e, RPS e Retenção de ISS):**
- `EhServCortesiaService` — equivalente a `EhServCortesia()`: bloqueia emissão de NFS-e para
  serviços de Suporte Digital de valor simbólico dentro da régua `_SUPORTEDIG`
- `AliquotaIssService` — a fonte única de alíquota de ISS (ver correção estrutural abaixo)
- `PrazoCancelamentoNfseService` — equivalente a `fValDiasParaCancNFS()`: prazo de cancelamento de
  NFS-e por combinação município+serviço (`0`=nunca, `99`=fim do mês de emissão, senão dias
  corridos), reaproveitando `FeriadoService#retornaDiaUtil` (módulo Parâmetros, 08d) para o ajuste
  de fim de mês
- `TipoServicoNfse`/`CancelamentoServicoPorTipoService` — equivalente a `CancServNFServ()`: decide
  se a NFS-e vinculada a um serviço cancelado é cancelada automaticamente (Suporte Digital/NIO/Fast
  Prime sempre; Instalação só quando é o único serviço da nota; demais tipos nunca)
- `ResultadoRetencaoIss`/`RetencaoIssService` — equivalente a `PesqAliqISS()`: retenção de ISS na
  fonte (nunca para pessoa física; para pessoa jurídica, só quando o tipo de serviço está na régua
  de retenção e há alíquota cadastrada)
- API REST ainda não exposta — mesmo motivo de 02b/02c

**Correção estrutural em `AliquotaIssService` (achado 🟡 confirmado, fallback silencioso de ISS)**:
a Fase 2 documenta 5 caminhos divergentes de resolução de alíquota de ISS no legado, um dos quais
(`fValCadAliqIss`, o único de fato exercitado no fluxo vigente de emissão) já falha corretamente
quando não há cadastro — os outros 4 são código morto ou assumem silenciosamente 5%/2% hardcoded.
Em vez de replicar os 5 caminhos (perpetuando o fallback silencioso onde ele ainda seria
alcançável), `AliquotaIssService` implementa só o caminho vigente e correto: lança
`RegraNegocioException` quando não há alíquota cadastrada, nunca assume um percentual-default.

**Deliberadamente fora desta leva de 02d** (ver Javadoc de cada classe para a citação completa):
- **Achado 🔴 não corrigido, fora do escopo desta reescrita**: `lib_tax.prg:563-564` — o bloco de
  cálculo do IBS Municipal parece consultar a alíquota efetiva **da UF** em vez da municipal (bug
  de copiar-e-colar aparente). Como todo o bloco IBS/CBS já está deliberadamente fora desta
  reescrita (reforma tributária ainda "em desenvolvimento ativo" na própria fonte, ver abaixo),
  esse achado fica só documentado aqui para quando o bloco for retomado — **não** foi corrigido
  nem replicado, porque a função em si não foi portada.
- Layouts de XML específicos por município (Salvador, Osasco, Pinhais, Mogi das Cruzes, Barueri,
  Rio de Janeiro, Taboão da Serra, Votorantim — cada um com estrutura RPS/NFS-e própria) e a
  transmissão real do RPS ao webservice municipal
- `emiss_nfcompl.prg` (ferramenta de back-office para Complemento de ICMS) — já documentado como
  fora do "caminho quente" de vendas

**Deliberadamente fora desta primeira versão** (ver Javadoc de cada classe para a citação
completa):
- Resto de 02b — **IBS/CBS (Reforma Tributária, EC 132/2023)** deliberadamente não portado: a
  própria Fase 2 descreve essa área do código-fonte como "em desenvolvimento ativo" (mudanças de
  novembro/2025 a março/2026), sem localizar a lógica de convivência/transição com os tributos
  tradicionais (2026-2032) nem confirmar que as alíquotas-default (IBS-UF 0,1%, CBS 0,9%) são
  regra de negócio permanente e não placeholders de homologação — portar um cálculo fiscal para um
  alvo que a própria fonte da verdade considera instável arriscaria fabricar uma regra que já
  estará errada quando a reforma se estabilizar; também não localizado: Imposto Seletivo (nenhuma
  rotina de cálculo encontrada, só menções de campo). Dentro de ICMS-ST: a checagem de convênio/
  protocolo interestadual (`Apl_ST_Transf_Interest`) e a relação exata entre `IsContribuinte` e
  aplicabilidade de ST (a Fase 2 não formaliza uma condição booleana explícita). Dentro de PIS/
  COFINS: a composição completa de `vOutro` (múltiplas exceções condicionais por tipo de
  documento/filial) e `Aliquota_Diferenciada_Piscofins` (imunidade/alíquota zero/diferenciada por
  NCM+UF, ponto de chamada não localizado pela própria Fase 2)
- Resto de 02d — layouts municipais de XML/RPS e transmissão real ao webservice de cada
  município, e `emiss_nfcompl.prg` — ver "Deliberadamente fora desta leva de 02d" acima
- Resto de 02c — a montagem/transmissão real do XML (`Gera_Nfe`, 4 cópias divergentes já
  sinalizadas pela Fase 2 como precisando de unificação antes de portar), o tratamento do retorno
  assíncrono da SEFAZ (hoje vive fora dos fontes `.prg`, no lado Karaf/integrador — a própria Fase
  2 recomenda localizar esse código Java antes de reimplementar), inutilização de numeração por
  faixa (`FINUTNFE`), as ferramentas de correção de NF rejeitada (`ajusta_nfe_tz.prg`,
  `corretor_nfe.prg`, `nfe_corretor.prg` — esta última com a única regra de auto-correção 100%
  automática do domínio, restrita a duas mensagens de rejeição específicas), e o restante de
  `Cancela_NF()` (~5.800 linhas, mais de 50 tabelas satélites: reversão de estoque, contas a
  receber, hexadecimais/fichas técnicas, trocas, WMS/SAP, comissões — a própria Fase 2 não cobriu a
  função inteira e recomenda levantamento dedicado antes de uma reimplementação completa)
- Pendência de captura de IMEI/hexadecimal e "self-healing" automático de rejeição de NFC-e/SAT/MFE
  (restauração de pedido sob número novo)

## Módulo Fiscal Entrada e EDI de Compras

Décimo primeiro módulo — uma expansão do escopo original de Fase 3 (que planejava dez módulos,
ver [`docs-claude/00-visao-geral.md`](../docs-claude/00-visao-geral.md)), decidida depois que o
décimo módulo (Fiscal Saída) fechou todo o backlog então planejado. Baseado em
[`docs-claude/business-rules/09-fiscal-entrada-edi-indice.md`](../docs-claude/business-rules/09-fiscal-entrada-edi-indice.md)
(+ 09a-09d, o módulo completo) — cobre notas fiscais de entrada (`ERENT`/`ERECOMP`/`EREMAT_CP`): compra,
devolução de venda, e a decisão "só livro fiscal"; o núcleo de custo por filial/rebate de
fornecedor (`ECREPOSUF`/`ECREBATE`/`ECREBPOS`); o algoritmo de "quanto repor" do motor EDIFAT
(`EDICPG`/`EDISVEN`) e o gate de venda contra saldo `EDIDISP`; e as regras de decisão do
agendamento de carga em doca (`CARGAENT`/`CARGAENTCP`) e da contabilização automática para SAP
(`FSAPCTB`). Com isso, todos os quatro sub-temas do índice de Fase 2 deste módulo (09a-09d) têm
pelo menos uma leva de regras de decisão portada.

**Implementado (09a, parte 1 — Fluxo de Nota de Entrada):**
- `NotaFiscalEntrada` — cabeçalho de `ERENT` (subconjunto desta primeira leva, mesmo princípio de
  profundidade-sobre-amplitude do resto do pipeline)
- `RestricaoTipoDocumentoAutomaticoService` — equivalente a `if lAutom .and. C1 != "AG"`
  (`Reg_NF_Estoq`): entrada automática (EDI) só aceita `TTIPDOC = "AG"`; `"CG"` só manual
- `DuplicidadeNotaEntradaService` — a checagem de NF duplicada por fornecedor (`lxm`/`lxm1`),
  com os dois níveis de severidade do legado (aviso para série diferente, bloqueio hard para
  mesma série — e mesmo CFOP quando a régua `_PERMITE_NF_REPET` está ligada)
- `PrazoDevolucaoVendaService` — o prazo de 45 dias ("art. 452") de devolução de venda, com a
  mesma exceção-por-usuário-resolvida-pelo-chamador já usada em `PrazoCancelamentoService`
- `VinculoDevolucaoVendaService` — o vínculo bidirecional gravado em `FRSAID` (`SNFENTR`/
  `SSERIE_DV`) logo após a emissão da NF de devolução
- `DecisaoRegistroFiscalEntradaService` — a escolha `ERECOMP` (movimenta estoque) vs.
  `EREMAT_CP` (só livro fiscal) modelada explicitamente como decisão de caminho de processamento
  na entrada do fluxo (não condição por item), cobrindo os seis pontos de chamada de
  `Reg_NF_Ent_LF` documentados na Fase 2
- `CalculoImpostoLivroFiscalService` — os cálculos de ICMS/IPI/base de PIS-COFINS de
  `Reg_NF_Ent_LF`, reaproveitando `ArredondamentoFiscalService#truncar` (módulo Fiscal Saída,
  `myround()`) — mesma distinção truncamento-não-arredondamento já estabelecida no domínio fiscal
- API REST ainda não exposta — serviços de cálculo/decisão puros, primeira leva do módulo

**Implementado (09a, parte 2 — Cancelamento de Nota de Entrada):**
- `TipoDocumentoBloqueadoCancelamentoEntradaService` — a lista fixa de tipos proibidos de
  cancelamento (`canc_dev.prg:219-222`, `RFS36934`/"PCR Cancelamentos")
- `ConsistenciaCancelamentoEntradaService` — os bloqueios de pré-condição de `canc_dev.prg`
  (FBA, confirmação WMS) seguidos de `Consiste_Canc_Entrada` (já cancelado, mês fechado,
  `CancNotaForaMes`, DV lançada no caixa, troca vinculada ativa), com curto-circuito na mesma
  ordem do legado e as mensagens literais originais
- A checagem de **prazo legal SEFAZ** dentro de `Consiste_Canc_Entrada` é a mesma regra 168h/24h
  do lado de saída (`ganlib3.prg:16737-16769`, idêntica a `:16529-16548` conforme a própria Fase
  2 confirma) — reaproveita `PrazoCancelamentoService` do módulo Fiscal Saída em vez de duplicar
  a lógica; herda também o mesmo 🔴 achado de compliance não resolvido (prazo e bypass
  administrativo são parâmetros de sistema, não constantes — ver seção equivalente em Fiscal
  Saída)
- API REST ainda não exposta — mesmo motivo da parte 1

**Implementado (09b — Custo por Filial e Rebate de Fornecedor):**
- `CustoPorFilialService` — a decisão de granularidade de `ECREPOSUF` (por UF vs. por UF+filial),
  equivalente a `lCusto_por_Filial := RUFIL $ Regua("_FILCUSTOREP_EXC")` (RFS37004) — avaliada
  **registro a registro**, não por um flag global único
- `StatusRebatePosicao`/`StatusRebatePosicaoService` — equivalente a `ret_stsreb()`: o status de
  uma posição de `ECREBPOS` não é persistido, é recalculado a cada consulta nesta ordem exata de
  prioridade (inclui o achado 🟡 replicado literalmente: "ND Emitida" tem prioridade sobre
  "Cancelado", então uma posição cancelada após ND emitida nunca aparece como cancelada)
- `ToleranciaPagamentoRebateService` — a conciliação de recebimento de `cpmail.prg` (Etapa 02/19):
  valor total da ficha, valor efetivamente recebido (nunca ultrapassa o total) e a tolerância de
  R$ 2,00 para considerar uma ficha "paga" — mesma tolerância usada em `reb_pre()`
- `CalculoRebateLiquidoService` — equivalente a `dgVbUnRe()`: o valor líquido do rebate é sempre o
  bruto deflacionado pela alíquota **combinada** de PIS/COFINS, nunca por alíquotas separadas
- `FormaAplicacaoRebate`/`FormaAplicacaoRebateService` — a derivação de condição de pagamento
  (`JCPG`) a partir da forma de aplicação do rebate (`BFORM`) na geração automática de Nota de
  Débito
- `PermissaoExclusaoRebatePosService` — equivalente a `ExRebPosFut()`: só o usuário que criou a
  posição ou um usuário master pode excluir fisicamente uma posição de rebate com vigência futura
- API REST ainda não exposta — mesmo motivo das levas anteriores

**Implementado (09c — Algoritmo de Reposição Automática e Gate de Venda EDI):**
- `QuantidadeSugeridaReposicaoService`/`CoberturaReposicaoService` — os 3 passos do algoritmo de
  "quanto repor" do motor EDIFAT (`edifat.prg`): quantidade sugerida a partir de `EDISVEN`
  (**inclui o achado 🔴 replicado literalmente**: possível dupla contagem de `GDAY` quando o
  produto tem `EQTVENDMED` projetado, não corrigido — ver Javadoc), cobertura como o **maior**
  entre a quantidade sugerida e o estoque mínimo fixo (não um OU exclusivo, apesar de como as
  telas de consulta/manutenção dão a entender), e a decisão final de gerar pedido
- `GateVendaSaldoEdiService` — equivalente a `ChkSaldoEDI()`: o gate de venda no PDV/pré-venda
  contra o saldo de `EDIDISP` (livro-razão de disponibilidade negociada com o fornecedor — **não**
  uma lista de produtos participantes, correção de uma leitura equivocada da Fase 1), com a
  liberação por `DLIMITAVF="N"`
- `StatusDisponibilidadeEdiService` — a tradução em tela de `EDIDISP.DSTATUS`/`EDIASPACK`
  (`cm_most_estoq.prg`), com a regra "Pack 0" sobrepondo todas as demais
- `FornecedorParticipaReposicaoAutomaticaService` — equivalente a `fornedi()`: só fornecedores com
  `EDIGER.EXECUTOR="EDIFAT"` (o motor que calcula e gera pedido — distinto do motor "EDI" que só
  exporta relatório de estoque/venda estilo VMI, dois motores que a Fase 1 tratava como um só)
  podem ter parametrização de `EDICPG` gravada
- `ExpurgoDisponibilidadeEdiService` — o expurgo de `EDIDISP` exige as **duas** datas antigas
  simultaneamente (E, não OU) — replicado literalmente, achado de validação humana não resolvido
- API REST ainda não exposta — mesmo motivo das levas anteriores

**Implementado (09d — Agendamento de Carga em Doca e Contabilização SAP, último sub-tema do módulo):**
- `HomogeneidadeAtributoCargaService` — a regra genérica de homogeneidade de carga (a primeira NF
  agendada define o valor do atributo — Crossdocking ou "possui número de série" —, NFs seguintes
  divergentes são rejeitadas), equivalente a `gan_1.prg:665-699`
- `DivergenciaRecebimentoCargaService` — o mecanismo de tolerância/divergência de recebimento (não
  há percentual configurável): quantidade recebida nunca excede a faturada, e detecção de
  "devolução total" quando nenhum item foi efetivamente recebido (atalho que só se aplica fora de
  filiais WMS)
- `ReferenciaSapDecodificada`/`DecodificacaoReferenciaSapService` — o parser de posição fixa de
  `FSAPCTB->REFERENCIA`, incluindo a sutileza replicada literalmente do preenchimento de 3 espaços
  na chave de busca em `ERENT` (ausente na chave de `FRSAID`)
- `ContaContabilReferenciaService` — a resolução de conta contábil por prefixo de `REFERENCIA` na
  fila `FSAPCTB → FMOVCTB` (**replica literalmente o achado 🔴** de que a mesma conta é usada para
  NF de Saída e de Entrada, com o comentário do código-fonte da entrada copiado do de saída — não
  corrigido, ver Javadoc) — e sem fallback: prefixo não reconhecido é silenciosamente ignorado,
  igual ao legado
- `JanelaExpurgoFsapctbService` — a janela de retenção mínima de 60 dias do modo incremental de
  `AtuBaseSAP()`
- `FiltroTipoFsapctbService` — o filtro `TIPO IN ("DR","KR")` que decide quais registros de
  `FSAPCTB` a fila de contabilização processa
- API REST ainda não exposta — mesmo motivo das levas anteriores

**Correção importante herdada da Fase 2 (não desta reescrita)**: a hipótese original de que
`sap_cont_auto.prg` seria "o motor de contabilização automática" não se confirma — é uma **tela de
reconciliação manual de CSV** (CAT42/BITSYS), operada por clique do usuário; `FSAPCTB` é alimentada
**exclusivamente por importação de arquivo texto externo** (`AtuBaseSAP()`), não por nenhum motor
de geração de lançamentos encontrado no código-fonte GAN. Esta reescrita trata `ContaContabilReferenciaService`
como parte de um **importador de arquivo com parser de posição fixa**, não como um motor de
cálculo — mesma reclassificação já refletida no índice do módulo.

**Deliberadamente fora desta leva** (ver Javadoc/seção "Pontos que exigem validação humana" do
documento de origem para a citação completa):
- Os efeitos colaterais de efetivação do cancelamento (`canc_dev.prg:293-330`): recálculo de
  preço de reposição no mesmo dia (`rmRPrecoSKU`), notificação de manifesto eletrônico
  (`Envia_MDe_ONR`), cancelamento de Gift Card VTEX e a efetivação/desfazimento no WMS
  (`wms_gera_efetiva_carga`) — só a decisão de **se pode cancelar** foi portada, não os efeitos
  de integração que seguem a decisão
- O vínculo com troca ativa (`ganlib3.prg:16795-16834+`) tem "lógica não totalmente lida — duas
  implementações paralelas Oracle/legado" segundo a própria Fase 2; a condição de bloqueio foi
  portada, mas a mensagem de bloqueio não é uma citação literal do legado (não confirmada pela
  Fase 2)
- Restrições de autorização/prazo hardcoded por nome de pessoa física e por marca de fornecedor
  descontinuada (`gan_1.prg:17734,17739-17744,18071-18083`) — mesmo antipadrão já documentado em
  outros módulos; a Fase 2 recomenda confirmar com o time de negócio antes de modelar como papel/
  permissão, não portar os nomes literalmente
- `entrada_autom()` — item fictício gravado em `EREMAT_CP` (código `40`, R$ 0,01) com comentário
  `// Confirmar` do próprio autor original no legado — não portado sem validação fiscal explícita
- `corretor_nfe.prg` — o corretor de NFe de entrada rejeitada por casamento de texto livre da
  mensagem SEFAZ, incluindo as duas correções que alteram cadastro de terceiro
  (`SCADGER->RINSC`/`RME`) como efeito colateral permanente — mesmo achado 🟡 já documentado no
  índice do módulo; portar exigiria primeiro migrar para código de erro estruturado da SEFAZ
- `Cancela_NF` (`ganlib3.prg:10464-16259`, ~5.800 linhas, compartilhada entre saída e entrada) —
  só o núcleo do lado de saída foi lido/portado em Fiscal Saída (02c); o ramo de entrada
  (estorno de estoque, reversão contábil) não foi lido em profundidade nesta rodada da Fase 2
- Contabilização (`atualizabasectb.prg`) e as extrações fiscais EFD/SPED vivas
  (`extracao_robo.prg`/`extr_nf_es_filiais.prg`) — ambas não lidas em profundidade pela própria
  Fase 2; a primeira tem inclusive um comentário de conta contábil suspeito de estar copiado do
  lado de saída (achado #8 do documento de origem)
- API POSA (`api-posa.prg`, `geraNfAntecipado()`) — a própria Fase 2 marca como possível código
  incompleto/inalcançável (opera sobre uma variável nunca populada antes do uso)
- Resto de 09b: o ciclo de vida completo de `ECREBATE`/`ECREBPOS` como entidades persistidas
  (criação, dupla aprovação — que a Fase 2 mostra ser, na prática, aprovação única com um clique —,
  geração automática de Nota de Débito/NF de Serviço como efeito colateral, notificação por
  e-mail, interromper/cancelar/excluir com seus lançamentos contábeis) — só as regras de decisão
  puras (status, tolerância, forma de aplicação, permissão de exclusão) foram portadas, não o
  workflow completo nem a persistência; inclui também o achado 🔴 de que o controle de limite de
  rebate (`EQUANT`/`EQUANT_US`) nunca foi de fato operacionalizado no fluxo prospectivo, e que o
  rebate em tempo real de venda migrou para um schema paralelo `RB_FICHA_REBATE*` não coberto
  pelas tabelas legadas documentadas nem por esta leva; a fórmula de valor base do rebate (`BTIP`
  R/M, seção 4.1 do documento de origem) não foi portada por ter uma variável (`nUnitBase` no
  ramo "R") cuja inicialização não está no trecho lido pela própria Fase 2
- Resto de 09c: **o achado 🔴, quarto caso confirmado do projeto, de aprovação automática de
  pedido de compra sem gate humano em `edifat.prg`** (o pedido nasce já `APROVADO_PARA_ENVIO_AO_
  FORNECEDOR`, pulando `PENDENTE_APROVACAO`) — só a decisão de **quanto**/**se deve** repor foi
  portada, não a geração/auto-aprovação do pedido de compra (`JCADOC`/`JCOMP`) em si; também fora:
  os dois motores de importação/exportação de arquivo texto (`edi.prg`, `ediimp.prg`, incluindo os
  dois bugs de variável confirmados — `frsaid->stipdoc` em vez do tipo da devolução, e `cSql` não
  declarada em `ediimp.prg:302`), a apuração de venda média com ajuste de ruptura/sazonalidade
  (`edi_svendas.prg`, Passo 1 do algoritmo — recebida aqui já resolvida pelo chamador), a baixa de
  saldo `AtuSaldoEDI` (ordem de escolha de fornecedor, efeitos colaterais de e-mail) e o
  tratamento especial do CD "6V"/Just in Time
- Resto de 09d: a tela de agendamento de carga (`cargaent()`) e o submenu de conferência/
  fechamento/efetivação (`entradanf()`) em si — numeração diária de carga, integração com
  WMS/coletor de dados, impressão de etiquetas, e a geração do remito `ERENT` durante
  `EFETIVA_ENTRADA` (a própria Fase 2 não localizou o `DbAppend` direto — presume-se delegada a
  `Reg_NF_Ent_LF()`/`Reg_NF_Estoq()` por tipo de operação, não mapeadas nesta rodada); o
  importador `AtuBaseSAP()` em si (leitura de arquivo texto de largura fixa `sap*.txt`, cuja
  origem externa ao GAN não foi localizada pela própria Fase 2), a fila `atualizabasectb.prg`
  completa (orquestração, idempotência via `FMOVCTB`), `sap_cont_auto.prg` (reconciliação manual
  de CSV CAT42/BITSYS) e a tabela de indireção `ECADMOVSAPC`/convenção implícita de `ICAMPO`
  (texto interpretado via macro `&`, sem uma linguagem de fórmula única — a própria Fase 2
  recomenda um levantamento dedicado de todos os consumidores antes de modelar como engine)

## Decisões de design que precisam de validação do time de negócio antes de produção

1. **`StatusCadastro`** (`CreditoService`) — consolida os 4 mecanismos de bloqueio do legado
   (manual, inadimplência, SPC/Serasa, interestadual) num único campo com ordem de precedência
   explícita. O legado permitia que esses 4 estados coexistissem; se isso for necessário na
   prática, o modelo precisa virar um relacionamento 1:N antes de ir para produção.
2. **Migração de senhas existentes** — como `LE_CRIPTO` é uma cifra reversível (não um hash),
   não é possível "re-hashear" as senhas do legado para BCrypt sem primeiro decifrá-las. Uma
   rotina de migração one-off precisa decidir entre (a) decifrar e re-hashear, ou (b) forçar
   troca de senha no primeiro login.
3. **Precisão de campos monetários** — o legado nunca teve DDL disponível para confirmar
   escala/precisão exata (ver Fase 1); usados valores por convenção, a confirmar com o time
   financeiro antes de migrar dados reais.
4. **Bloqueio de saldo negativo** (`MovimentoEstoqueService`) — o legado tinha um
   `VerificaEstoqueNegativo` cujo comportamento exato (bloqueio vs. só auditoria) não foi
   confirmado na Fase 2. Aqui bloqueia por padrão (`gan.estoque.permitir-saldo-negativo=false`)
   — mudar só após confirmar o comportamento real de produção.
5. **Percentuais de taxa administrativa/tributos** (`TaxaAdministrativaService`) — 10%/30%/27,1%
   hardcoded em `trocas.prg`, tornados configuráveis (`gan.trocas.taxa-administrativa.*`), mas
   ainda usando os mesmos valores do legado — confirmar vigência atual com a área fiscal/
   financeira antes de produção.
6. **Alçada de aprovação simplificada** (`AprovacaoTrocaService`) — o legado tem exceções por
   nome de usuário, por tabela de venda e por motivo específico (ex.: gerente da "tabela
   vendedora" para motivos de erro do lojista) que esta reescrita não replica, usando só papel/
   grupo + janela de dias. Validar com o time de operações se essa simplificação é suficiente.
7. **Prazos fixos de elegibilidade** (`RegraElegibilidadeService`: 7/15/30/45 dias, CDC art. 49)
   — mantidos idênticos ao legado, mas sem as exceções por categoria de produto (celular, HP/
   Compaq) documentadas na Fase 2; confirmar se essas exceções ainda são necessárias.
8. **Relação `M_OLD`/`MNEWCOD` (origem MDM) vs. `MFLIN`/`DTFLIN` (origem GAN)**
   (`CicloVidaProdutoService`) — dois flags de ciclo de vida com dois "donos" de sistema
   diferentes no legado. Confirmar se devem permanecer distintos no sistema novo ou ser
   unificados.
9. **Semântica de `EDIDISP->DSTATUS`** (`CicloVidaProdutoService#atualizarBloqueioPedidoAntecipado`)
   — só se confirmou que o valor `2` liga o bloqueio; o significado dos demais códigos não foi
   localizado na Fase 2. Confirmar o layout completo do EDI de disponibilidade do fornecedor.
10. **Variante de custo "bonificada" (CDPB)** (`CustoReposicaoService`/`VarianteCusto`) — não
    portada; a regra de elegibilidade original foi comentada no legado e substituída por
    verdadeiro incondicional, candidato a bug. Decidir com o time de precificação se/como portar.
11. **Percentuais/valores fixos hardcoded de `ComisProd()`** (`ComisProdService`) — seis das doze
    regras (1,5% automação, R$6/6% garantia, R$3/3% seguro legado, R$5 combo, R$8 default, limiar
    de R$100) viraram configuráveis (`gan.comissoes.comis-prod.*`), mas ainda com os mesmos
    valores do legado — confirmar vigência atual com o time comercial antes de produção.
12. **Data de corte "Nova Seguradora"** (`ComisProdService`, `gan.comissoes.comis-prod.seguro.
    data-corte-nova-seguradora`) — a Fase 2 não localizou a data exata de `EhNovaSegRoubo()`; o
    valor configurado (`2010-01-01`) é um placeholder que precisa de confirmação do time de
    negócio antes de produção.
13. **Coluna `TETO_FAT` como percentual, não valor monetário** (`ComissaoMistaService`) — a Fase 2
    já registra que o nome da coluna `COMISSAO_MISTA_PERCENTUAL.TETO_FAT` sugere um valor
    monetário, mas o código a usa como taxa percentual sobre o excedente; replicado como
    percentual aqui, mas vale confirmar com o time de banco de dados antes de produção.
14. **Alçada exigida em `TransferenciaTitularidadeCreditoService`** — o legado (`movcredito.prg`)
    não exige alçada nesse fluxo; esta reescrita exige, por analogia com `LiberacaoCreditoService`.
    Confirmar com o time de auditoria/segurança se esse nível de controle é o desejado ou se há um
    motivo de negócio para o fluxo original ser mais permissivo.
15. **`SGANGER` (gerência de tabela/filial) não modelada como entidade** (`AlcadaCreditoService`,
    `GerenciaTabelaFilial`) — quem chama resolve a lista de gerências do usuário externamente,
    mesmo tipo de simplificação já feita no módulo Cadastros para `GANSAFETY`/`GANSAFEMOD`.
16. **`RUSERBX = 'FINANC.'` com dois significados** (`EstornoPixService`) — mesmo valor sentinela
    já usado em `01a-cliente-fornecedor-credito.md` para "bloqueado financeiro" e aqui para "baixa
    automática de estorno PIX", replicado idêntico ao legado; considerar separar em campos/enums
    distintos antes de produção (mesmo achado já registrado para `RUSERBX`/`RSTATUS` na Fase 2).
17. **Proteção de overflow adicionada a `NFS2`** (`GeradorIdService`) — o legado não tinha
    nenhuma; esta reescrita adiciona o mesmo reinício em 1 já usado por `NFSERVICO`/`NFCE`.
    Confirmar com o time fiscal se reiniciar o contador é aceitável ou se `NFS2` precisa da mesma
    rotação de série que `NOTAFISCAL` tem.
18. **`_SEQUENCES_INATIVAS` assumida vazia em produção** — o gerador de IDs suporta os dois
    caminhos (sequence/legado), mas o comportamento esperado em produção não foi confirmado pela
    Fase 2. Consultar o valor real dessa régua antes de assumir que o caminho legado é só teórico.
19. **Pool `FREMCONT` não portado** (`GeradorIdService`) — overflow de `DOCINT` sempre aborta
    aqui; filiais CD (63/Caj3) que no legado consomem de um pool de números reservados
    precisarão desse mecanismo antes de produção, se ainda for necessário.
20. **Bug `[C3]` de `Retorna_CfOP()` — comportamento correto ou compatível?** (`CfopService`) —
    esta reescrita sempre aplica a lógica documentada como correta (`R2` considera substituição
    tributária). Confirmar com o time fiscal se isso pode gerar CFOPs diferentes dos já emitidos
    historicamente para devoluções `"R2"`, e se isso é aceitável ou exige uma regra de transição.
21. **Tabela `SufixoCfop` vazia** (`CfopService`) — a reescrita não tem, ainda, o mapeamento real
    de ~30 tipos de movimento para seus sufixos de CFOP; precisa ser levantado com o time fiscal
    a partir dos dados de produção (ou da régua `_RNOP` atual) antes de qualquer uso real.
22. **`SNOP`/`CALENDARIO` sem tela de manutenção portada** — a Fase 2 não encontrou nenhum ponto
    de gravação ativo para nenhuma das duas tabelas; confirmar se são povoadas via SQL direto/DBA
    ou por sistema externo antes de decidir se o sistema novo precisa de telas de cadastro.
23. **Evento 16 (cancelamento de Devolução de Compra) nunca disparado** (`ArquivamentoFichaService`)
    — no legado, cancelar a NF que fechou uma ficha técnica não a reabre automaticamente; a única
    via é `recuperar()` manual. Replicado idêntico aqui; confirmar com o time de negócio se o
    cancelamento de NF deveria reabrir a ficha automaticamente na reescrita.
24. **Orçamento aprovado sem segregação de funções** (`OrcamentoAtService`) — qualquer usuário
    pode aprovar, inclusive quem lançou; a Fase 2 marcou como ponto de validação (não bug
    confirmado), então o comportamento do legado foi replicado sem gate. Decidir antes de
    produção se isso precisa de alçada.
25. **Filtro anti-fraude de série "fake" reimplementado por inferência** (`CriacaoFichaService`,
    equivalente a `valida_char()`) — o código-fonte de `valida_char()` em si não foi lido pela
    Fase 2 (só seus efeitos observados: rejeita `"12345"`, `"111111"`, `"AAAAA"`); a regra aqui
    (todos os caracteres iguais, ou sequência numérica simples) é uma aproximação razoável, não
    uma tradução linha a linha — confirmar contra o algoritmo real antes de produção.
26. **Tabela `PISCOENT` vazia** (`PisCofinsEntradaService`) — assim como `SufixoCfop`, esta
    reescrita não vem com os dados reais de produção; precisa ser populada a partir da tabela
    legado antes de qualquer uso real.
27. **Ordem da cascata de `PISCOENT` dentro do mesmo nível de especificidade** — preservada
    caractere por caractere em relação ao legado (LINHA+PROD antes de LINHA+TIPOMOV antes de
    PROD+TIPOMOV, no nível de 2 exatos), embora a Fase 2 confirme que isso não afeta o resultado
    hoje (cada combinação é uma busca por chave exata distinta). Documentar com o time fiscal caso
    a tabela um dia venha a ter entradas ambíguas.
28. **`STCONTROLE` sem estado "pendente" explícito** (`ControleIcmsSt`) — a ausência de registro é
    o único sinal de pendência, idêntico ao legado. Confirmar com o time fiscal se o sistema novo
    deve continuar assim ou ganhar um estado explícito de "aguardando pagamento" (ponto de
    validação humana #1 da Fase 2 para este sub-tema).
29. **`importarComoPago` sem validação de valor/guia** (`ControleIcmsStService`) — replica
    fielmente o risco documentado de `importa_dados()`: qualquer arquivo/chamada marca o item
    como pago sem conferência de valor. Decidir antes de produção se o sistema novo exige
    casamento de valor ou conferência por amostragem.
30. **Cancelamento de NFS-e disparado automaticamente pela importação do retorno**
    (`ImportacaoRpsService`) — a única "aprovação humana" é a confirmação genérica de processar o
    arquivo inteiro, antes de saber quais notas dentro dele estão canceladas; não há tela de
    confirmação específica por nota. Replicado idêntico ao legado; confirmar com o time fiscal se
    isso é aceitável no sistema novo (ponto de validação humana #4 da Fase 2 para este sub-tema).
31. **`NfseContabilizacaoService` não é idempotente por design** — assume ser chamado uma única
    vez, logo após importar um arquivo específico (como o legado, que filtra por nome de arquivo).
    Chamar de novo sobre uma nota já contabilizada e cancelada dispara nova contabilização
    (presumivelmente estorno, não confirmado na Fase 2). Não há transação amarrando esta avaliação
    à gravação da importação anterior — em caso de falha aqui, os dados já gravados não são
    desfeitos, igual ao legado (ponto de validação humana #5 da Fase 2).
32. **Papel de "Excelência Operacional" e de "usuário autorizado" em `AprovacaoNormaService`**
    (correção do achado #11/Bug E) — o legado restringia essas ações ao login `"ORLANDO"` (mais a
    régua `_excelencia` e `master`, dependendo da rotina); esta reescrita generalizou para um
    booleano resolvido externamente. Confirmar com o time de RH/Compliance qual papel real deve
    receber essa permissão antes de produção.
33. **"Divulgação" de norma aprovada não modelada** — o legado usa um campo memo de texto livre
    sem estrutura nem gate de sistema (`CDIVULGA`); decidir se o sistema novo deve formalizar esse
    controle (lista estruturada de destinatários/confirmações) antes de portar.
34. **Cobertura de auditoria de cliente ainda parcial** (`LogAlteracaoClienteService`) — só o
    gatilho de bloqueio/desbloqueio está implementado; mudança de status de Pessoa Jurídica e
    sincronização de Lista de Casamento (que já geravam log no legado) e as mutações mais usadas
    da API de cliente (cadastro, endereço, contatos — que **não** geravam log algum no legado,
    achado 🔴 da Fase 2) continuam fora. Decidir se a reescrita deve ampliar a cobertura antes de
    produção (possivelmente exigido por LGPD).
35. **Correções do `EXTPESQ` podem mudar a volumetria de campanhas já operacionalizadas**
    (`FiltroExtracaoService`, ponto de validação humana #1 da Fase 2 para este sub-tema) — os
    bugs 1/2/3/5 corrigidos aqui alteravam o comportamento real em produção há anos (ex.: vendas
    de automação nunca apareciam em nenhuma extração). Corrigir sem avisar a área de CRM pode
    fazer campanhas passarem a incluir/excluir clientes de forma diferente do histórico recente —
    confirmar com o time de negócio antes de ligar em produção.
36. **`SaldoTerceiroService` recalcula do zero, não incrementalmente** — mudança deliberada de
    estratégia em relação ao legado (ver correção estrutural na seção do módulo). Antes de
    produção, confirmar com o time de supply/fiscal que o volume de movimentos por chave
    (produto+parceiro) é pequeno o suficiente para recalcular a cada consulta sem problema de
    performance — se não for, a reescrita precisa de uma projeção materializada com invalidação
    explícita, não recálculo síncrono a cada chamada.
37. **`RateioCredito()` não implementado** (`CampanhaGarantiaService`) — a fórmula de cálculo
    pro-rata do crédito de devolução de serviço "Y" não foi lida pela Fase 2 (só a assinatura da
    chamada e o percentual fixo `0.8537` são conhecidos). Antes de portar este cálculo, é preciso
    uma leitura dedicada de `RateioCredito()` para confirmar a fórmula real, não assumir uma
    interpolação linear simples por semelhança de nome.
38. **`RHVEND` desconectado da apuração automática** (`PontosVendedorService`) — de código ativo
    localizado pela Fase 2, só o lançamento manual (`HPSONY`/`HPCLUBELG`/`HPBXMANUAL`, via
    `gan_abce.prg`) e o débito no PDV (`HPUSADO`) gravam em `RHVEND`; o motor de apuração
    automática por campanha (`campanha_apur.prg`, sucessor do `mpoint.prg` morto desde 2007) grava
    numa tabela diferente, `FVENDPTS`. Esta reescrita só cobre o que grava em `RHVEND`; decidir
    com o time de RH/campanhas se `FVENDPTS` deve alimentar `SaldoPontosVendedor` também, ou se são
    dois saldos legitimamente independentes.
39. **Checagem par/ímpar de marcações possivelmente invertida** (`ConsistenciaPontoService`) —
    replicada literalmente do código legado (bloqueia contagem **par**), não da intenção descrita
    no comentário/mensagem (que sugere bloquear **ímpar**). Validar com quem opera o TAC hoje qual
    dos dois comportamentos é o real antes de produção — ver correção deliberada (não aplicada)
    acima.
40. **Cargo sem `ConfiguracaoTac` associada libera silenciosamente** (`ConsistenciaPontoService`) —
    replica o comportamento do legado (`TAC_PontoOK` sem `aParamTAC` não entra no bloco de
    validação e retorna liberado por padrão); confirmar se isso é aceitável ou se deveria ser erro
    de configuração bloqueante.
41. **Autoliberação de hora extra pelo próprio funcionário** (`LiberacaoHeService#autoliberar`)
    dentro da janela de tolerância (`intervaloAutoliberacaoSegundos`) não exige aprovação de
    terceiro, replicando o autoatendimento do legado — confirmar com RH se é intencional.
42. **Expurgo físico de marcações após 30 dias, sem arquivamento** (`ExpurgoMarcacaoService`) —
    replica a política agressiva do legado; confirmar requisito legal/trabalhista de retenção antes
    de manter esse mesmo prazo no sistema novo.
43. **Significado exato dos códigos de evento excluídos da contagem de ocorrência**
    (`ContagemOcorrenciaService`, `OC501..OC507`/`OOK01`/`OOK02`) — a própria Fase 2 não localizou
    uma tabela de domínio para esses códigos, só inferiu pelo padrão de uso que são eventos
    intermediários/informativos. Confirmar com o time de logística/transportadoras antes de
    produção.
44. **Campos de comissão/margem de `FOPECEL` não portados** (`OperadoraCelular`) — só `margemPosPago`
    foi modelado (uso confirmado no cálculo de markdown); os demais campos do legado
    (`FCOMISPOS/PRE`, `FVPCPOS/PRE`, `FADMFIX`, etc., vários com nomes truncados cujo significado
    exato a Fase 2 não conseguiu confirmar) ficam de fora até uma leitura dedicada de `ganlib2.prg`
    confirmar seus usos reais.
45. **Assimetria FTC/FTT em `DeterminacaoTipoTransporteService`** (08c) — a própria Fase 2 marcou
    como "validação humana recomendada" a lógica invertida entre os dois ramos de
    `FindTipTransp()` (achar em `ECIDENTCEP` → FTC num ramo, achar em `SCADGER` → FTT no outro).
    Confirmar com o time de logística se é intencional antes de produção; ver correção deliberada
    (não aplicada) acima.
46. **`PrecoCelular->dataCadastro` (`CDTCAD`) sobrescrita em todo update** (08b) — o nome do campo
    sugere "data de cadastro original", mas o legado grava a data corrente também em atualizações
    (mesmo achado da Fase 2 sobre o campo físico `CDTCAD`), perdendo a data de criação real a cada
    reimportação. Replicado tal como está; confirmar se é intencional (rastrear só a última
    importação) antes de produção.
47. **Semântica exata de `PlanoCelular->tecel`** (`ETECEL`, 08b) — só o nome e o domínio `S/N`
    foram confirmados no código-fonte; o significado de negócio não está documentado em lugar
    algum do legado. Precisa de confirmação com o time de negócio de celular antes de produção.
48. **Condição de "somente consulta" da fatura de frete não centralizada** (08c,
    `FechamentoFaturaFreteService#isSomenteConsulta`) — a própria Fase 2 recomendou mapear a
    máquina de estados completa antes de reimplementar (`ABERTA`→`EFETIVADA`), já que a condição
    real do legado combina 4 flags independentes (`tctp->tpbaix`, `fretes->tftctp`,
    `fretes->tfflagctb`, bloqueio de lançamento tardio). Esta reescrita replica a condição composta
    tal como está; consolidar num estado único explícito é uma refatoração recomendada, mas não
    feita aqui para não alterar semântica sem confirmação do time de negócio.
49. **Protocolo do serviço de Gestão de Créditos (GC) não modelado** (`GestaoCreditosClient`,
    Lista de Casamento) — a Fase 2 leu apenas o lado GAN (cliente) das chamadas à fila `MQOperacaoGC`;
    o contrato completo do serviço (schema de mensagens, política de retry/timeout) está fora deste
    repositório. Antes de produção, é preciso levantar esse contrato separadamente e decidir se a
    reescrita consome o GC pela mesma fila ou o substitui por uma API síncrona.
50. **Duplo sentido de `BSITUACAO=5`** (`StatusListaCasamento.BLOQUEADA`, Lista de Casamento) —
    o legado usa o mesmo código tanto para "Bloqueada" (`LC_BLOQUEIO()`) quanto para "Desativada"
    (`reimpaf()`). Esta reescrita modela um único valor, seguindo o mecanismo com código de
    leitura/escrita ativo; confirmar com o time de negócio se os dois sentidos são de fato o mesmo
    estado antes de produção.
51. **Critério de expurgo de ficha de homologação não aprovada não escolhido** (11c) — três
    rotinas divergentes no legado (30/35/60 dias, condições de aprovação diferentes, nenhuma
    considera `HAP_CAD`/`HAP_CON`); decidir com o time de Cadastro/Fiscal qual critério vira a
    política única da reescrita antes de implementar o expurgo.
52. **Ordem de aprovação da Ficha de Homologação não imposta** (`AprovacaoFichaHomologacaoService`,
    11c) — replicada como paralela (qualquer aprovador autorizado pode agir a qualquer momento),
    igual ao legado; confirmar com Cadastro/Fiscal se a ordem "Comercial → Financeiro → Cadastro →
    Contábil" deveria ser imposta antes de produção.
53. **`RegistroStatusAf#origemAf` (11b) — valor real de "veio do site" não confirmado** — a Fase 1
    documentou `LSTSTATUS.ORIGEM` como `"S"=Site`, mas a leitura do código de negócio pela Fase 2
    (§2.2) só encontrou o valor `"E"` sendo comparado/usado para esse sentido; `"S"` nunca aparece
    em nenhum `If cOrigem = ...` do repositório. Confirmar com uma amostra real de produção
    (`SELECT DISTINCT aforigin FROM fastservice.wslc_af_cabecalho`) antes de fixar o enum/validação
    correspondente em Java — por isso o campo é mantido como `String` livre, não enum, nesta
    versão.
54. **Status 2/3/4/8/9 de `StatusEventoAf` (11b) — candidatos a descarte desde 2019, nunca
    removidos** — o requisito RFS36835 (maio-junho/2019) já marcava essas chamadas de
    `GravaStatusAF` como `"(Descartar)"` em pelo menos 15 pontos do legado, mas nenhuma foi de fato
    removida em produção nos mais de 5 anos seguintes (achado 🔴 da Fase 2, §5.4). Esta versão
    replica os 9 códigos sem omitir nenhum, para não fabricar uma decisão de negócio; confirmar com
    o time de negócio quais ainda são consumidos pelo site antes de simplificar o enum.
55. **Fórmula de markup de `RecalculoPrecoService` emprestada de `revetb.prg`, não confirmada
    idêntica a `rtabelaE`** (08b) — a Fase 2 não documentou a fórmula exata de `rtabelaE` para
    markups/limites, só a forma geral ("fórmulas encadeadas"); esta reescrita usa a fórmula
    concreta confirmada para `revetb.prg` (mesmo cálculo sobre o mesmo campo `FTABPR`) como
    aproximação. Confirmar com o time de precificação se as duas rotinas realmente convergem para
    a mesma fórmula antes de tratar isso como definitivo.
56. **Bucket de comissão "M1" (2%) presente em `rtabelaE` mas não em `revetb.prg`**
    (`RegraComissaoTabelaPrecoService`, 08b) — a cascata de comissão por tabela/linha de produto
    está duplicada em pelo menos 3 lugares do legado; a leitura da Fase 2 sobre `rtabelaE` inclui
    um bucket de 2% para linha `"M1"` que a leitura sobre `revetb.prg` não menciona. Implementado
    aqui exatamente como documentado para `rtabelaE`, sem harmonizar as duas fontes — confirmar com
    o time de precificação se a divergência é real ou uma omissão de leitura.
57. **`BPRECO2 = INT(BPRECO1*.88/.88+.5)` é uma identidade matemática** (`RecalculoPrecoService`,
    08b) — coeficiente `.88/.88` cancela, resultando sempre em `BPRECO2 ≈ BPRECO1`, divergente do
    coeficiente `.82/.88` usado no campo equivalente de `fGravaPreco` (não portado nesta versão).
    Replicado literalmente sem "corrigir" para `.82/.88`, já que a Fase 2 não confirma qual dos
    dois é o comportamento correto.
58. **Passo (b) de `confmatpr.prg` não implementado — segundo eixo de replicação `BNUM=92,
    BFILIAL=71/63`** (`SincronizacaoTabelaMestreService`, 08b) — a própria Fase 2 marca esse passo
    como possivelmente redundante com o passo (c) (que varia `BNUM` em vez de `BFILIAL`), sem
    confirmação. Implementado apenas o passo (c), inequívoco; confirmar com o time de negócio antes
    de decidir se o passo (b) precisa ser recriado.
59. **Lista de tabelas replicadas (`71/58/FI/PS`) permanece hardcoded** (08b) — a Fase 2 recomenda
    extrair para configuração (qualquer nova tabela espelho hoje exige alteração de código-fonte
    em pelo menos dois arquivos do legado); esta reescrita replicou a lista como constante, sem
    migrá-la para régua/tabela de configuração — considerar essa extração antes de produção.
60. **Truncamento do texto de defeito para 36 caracteres não confirmado como bug** (10a,
    `FechamentoPedidoDevolucaoCompraService`) — `padr(ADEF4,36)` corta a observação de triagem
    original antes do append do tipo/número da NF final; a Fase 2 nota o risco de corte silencioso
    de observações mais longas mas não confirma se é comportamento intencional. Replicado
    literalmente, sem aumentar o limite por suposição.
61. **`PDEVCOMP->SFICHATEC` mantido só para replicar a precedência de fechamento** (10a,
    `FechamentoPedidoDevolucaoCompraService`) — a Fase 2 confirma que esse campo é código morto
    desde 2012 (substituído por `PDEVFICHAT`); modelado aqui apenas para que a ordem de checagem
    do §9.3 (SFICHATEC antes de PDEVFICHAT) fique testável, não porque se espere que pedidos novos
    o usem. Confirmar com o DBA se ainda existem linhas históricas antes de eventualmente remover.
62. **Campos e comportamento de rotação de `DOCNAOFISCAL`/`MOVFIN_MF` não confirmados** (Fiscal
    Saída/Parâmetros) — a Fase 2 documenta que `"DOCNAOFISCAL"`/`"MOVFIN_MF"` seguem "o mesmo
    padrão dual sequence-Oracle/contador-DBF" de `"NOTAFISCAL"`, mas não confirma os nomes exatos
    dos campos de `SPARAMTO` nem se a rotação automática de série se aplica a eles. Modelados aqui
    com campos próprios nomeados por analogia (`pnf_dnf`/`pnf_mf`) e sem rotação de série (decisão
    conservadora, não confirmada) — validar nomenclatura e comportamento com o time fiscal/DBA
    antes de migrar dados reais.
63. **Gatilho de `SerieFiscalService#decrementarSerie` não implementado** (Fiscal Saída) — a Fase 2
    descreve que `GetSerie()` decrementa a série quando "o próximo número já consultado" excede um
    limite, mas não confirma o valor desse limite nem a fonte exata. Os dois blocos de construção
    (seleção de campo de série, algoritmo de decremento) estão implementados e testados
    isoladamente; a orquestração de quando disparar o decremento durante a aquisição de número
    fica pendente até essa confirmação.
64. **Limites de valor de cupom fiscal (R$ 10.000) tratados como configuráveis, não hardcoded** —
    `DecisaoCanalEmissaoService` externaliza os quatro limites citados literalmente pela Fase 2
    (`gan.fiscal-saida.limite-*`) em vez de fixá-los no código; os valores-default replicam
    exatamente os literais do legado, mas por serem "legislação fiscal do estado" (texto da própria
    mensagem de erro), o time fiscal deve confirmar se algum limite já mudou por UF antes de
    assumir R$ 10.000 como universal.
65. **Bloco `lNovoCalculo` de `abc_icm()` não portado** (`FatorReducaoBaseIcmsService`, 02b) — a
    exceção que permite redução de base mesmo em venda interestadual para não contribuinte
    (`ficm_exc->ebc_7`/`ebc_12`, por alíquota interestadual de 7%/12%) é recebida como flag já
    resolvida pelo chamador (`excecaoReducaoInterestadualAplicavel`), não recalculada — depende de
    `FICM_EXC`, tabela de cadastro fiscal não modelada nesta leva.
66. **Percentual `nRedAtivo` de redução de ativo usado (filial Paraíba/CD 14) não localizado pela
    Fase 2** (`CalculoIcmsOperacaoPropriaService#aplicarReducaoAtivoUsadoParaiba`, 02b) — método
    exposto separadamente, não aplicado automaticamente em `calcular()`; confirmar a origem
    regulatória do percentual antes de habilitar por padrão.
67. **Estratégia de arredondamento fiscal deliberadamente não unificada** (02b) — ver "Correção/
    decisão de design" acima: mantidos os três comportamentos do legado (`Round`/`MyRound`/
    `Round_Tx`), explícitos por método em `ArredondamentoFiscalService`, em vez de normalizados
    numa única política — decisão tomada com base na recomendação mais específica (seção 11) do
    próprio documento de cálculo de impostos, que diverge da recomendação mais genérica do índice
    do módulo; caso o time fiscal prefira unificar, é uma migração posterior deliberada, não uma
    correção pendente.
68. **"Carga líquida" (`TemCargaLiquida`) não definida no código lido** (02b,
    `DeterminacaoAplicabilidadeIcmsStService`) — a Fase 2 não encontrou definição textual do que
    esse regime alternativo de ICMS-ST significa; recebida como flag já resolvida pelo chamador.
    Confirmar com o time fiscal se é um regime de tributação concentrada reconhecido (comum em
    convênios de combustíveis/bebidas) antes de assumir seu efeito de dispensa como universal.
69. **Dupla aplicação do fator de redução de base no ICMS-ST replicada sem correção** (02b,
    `CalculoIcmsStService`) — o fator é aplicado tanto sobre a alíquota do ST quanto, de novo,
    sobre a base final; a própria Fase 2 confirma que é intencional no comentário original mas
    marca como merecendo dupla-checagem aritmética. Não "corrigido" por não haver confirmação de
    que a aplicação dupla seja de fato um erro — pode ser a regra correta.
70. **Regras "5", "6" e "7" de exceção do ICMS-ST recebidas como booleanos já resolvidos** (02b,
    `CalculoMvaIcmsStService`/`CalculoIcmsStService`) — a Fase 2 cita essas exceções (`ganlib4.prg:
    53819-53861`) sem detalhar completamente as condições de disparo; os parâmetros
    `semAjuste`/`aliquotaStReduzidaMenorQueNormalComExcecao` deixam a decisão para quem tiver a
    leitura completa dessas exceções antes de fixar a lógica de resolução automática.
71. **Regra vigente de exclusão do ICMS da base de PIS/COFINS não pode ser determinada por data
    sem acesso ao banco de produção** (02b, `BaseCalculoPisCofinsService`) — a tabela
    `VIGENCIA_R_SAI_EXC_ICMS` (Oracle) não foi lida pela Fase 2; `RegraExclusaoIcmsBasePisCofins`
    é recebida já resolvida pelo chamador. Qualquer reprocessamento de NF histórica precisa
    primeiro extrair o conteúdo real dessa tabela antes de assumir qual regra vale para cada data.
72. **IBS/CBS (Reforma Tributária) deliberadamente não portado** — ver justificativa completa na
    seção "Deliberadamente fora desta primeira versão"; decisão de escopo, não uma lacuna a
    corrigir na próxima sessão — revisitar somente quando a Fase 2 confirmar que a implementação
    legada estabilizou (a própria fonte a descreve como em desenvolvimento ativo).
73. **🔴 Prazo legal de cancelamento — parâmetros não confirmados em produção** (02c,
    `PrazoCancelamentoService`) — `_PRAZONFECANCELA`, `_PRAZONFECANCELAEXCE` e `_PODECANLNFEHRS`
    são réguas, não constantes; a Fase 2 exige leitura do banco de produção antes de assumir 24h
    como prazo universal, e validação jurídica/fiscal explícita sobre a legalidade e a auditoria
    do bypass administrativo (`_PODECANLNFEHRS`) antes de portar esse mecanismo para produção.
74. **Formato de `_PRAZONFECANCELAEXCE` não documentado** (02c, `PrazoCancelamentoService`) — a
    Fase 2 não confirma o formato exato da string de exceções por UF ("ponto de risco de parsing
    incorreto"); por isso este serviço recebe o mapa já parseado pelo chamador, em vez de tentar
    interpretar a string bruta sem confirmação.
75. **Múltiplas cópias divergentes de `Gera_Nfe` não consolidadas** (02c) — a Fase 2 identifica
    pelo menos 4 implementações equivalentes (`ganlib3.prg`, `jrg_monitornfe.prg`,
    `Gera_Nfe_corretor` em `corretor_nfe.prg`, cópia local em `nfe_corretor.prg`) e recomenda
    unificar antes de portar; como a geração/transmissão real do XML fica fora desta leva (ver
    "fora desta versão"), a consolidação já nasce resolvida — quando o XML for portado, deve haver
    uma única implementação desde o início, nunca 4 cópias.
76. **Mapeamento de códigos de retorno da SEFAZ só existe em código desativado** (02c) — os códigos
    100/101/103 (sucesso) e as faixas de erro de cancelamento/inutilização só foram confirmados em
    `ler_retornonfe.prg`, hoje desativado (substituído pelo processo Karaf externo aos fontes
    `.prg`). A Fase 2 recomenda localizar e revisar o código Java/Karaf real antes de portar o
    tratamento de retorno assíncrono — não assumir que o mapeamento legado documentado ainda
    reflete o comportamento vigente.

**Itens 77-81 — resultado da varredura dedicada de "aprovação automática sem gate humano"** (item
9 dos "Próximos passos", solicitada depois dos 3 primeiros casos confirmados — `revetb.prg`/
Catálogo, `edifat.prg`/Financeiro-Fiscal Entrada, `rtabelaE`/Preços): a varredura sistemática de
todos os documentos de Fase 2 encontrou **mais 3 casos do mesmo padrão estrutural** (tag/campo de
aprovação preenchido incondicionalmente, sem alçada humana real) e **2 achados relacionados, mas
de mecanismo distinto** (gate humano ausente ou efetivamente contornado, não uma tag automática).
Nenhum dos 5 foi implementado nesta reescrita — são só documentados aqui, como os demais achados
de validação humana.

77. **`ger_nfdeb.prg` gera Nota de Débito de rebate 100% automaticamente** (Financeiro, 07c) — a
    rotina batch diária grava `JMANUAL := .F.` e não preenche nenhum dos campos de aprovação do
    data-model (`JAPROVADA`/`JDTAPROVA`/`JUSRAPROVA`), mesmo gerando uma cobrança financeira real
    contra o fornecedor. Confirmar com a área financeira/fiscal se isso é aceitável antes de
    portar `07c` (`docs-claude/business-rules/07c-pedido-compra-nota-debito.md:242-249,343-352`).
78. **Lançamento manual de pontos de campanha em `RHVEND` sem segunda validação** (RH, 10d) — o
    operador digita/remove pontos (moeda interna usável como pagamento no PDV) com apenas uma
    autoconfirmação `S/N` própria, sem checar contra vendas reais e sem trilha de auditoria
    (`TAC_GeraLog` não é chamado). O próprio documento de origem já classifica isso como
    "aprovação automática sem gate humano" (`docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md:333-353`).
79. **`TAC_LiberarHE` — autoliberação de hora extra pelo próprio funcionário** (RH, 10d) — dentro
    de uma janela de tolerância (30 min padrão), o funcionário libera sua própria hora extra sem
    autenticação de gerente; impacta folha de pagamento, mesmo padrão estrutural dos demais
    (`docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md:202-208`).
80. **`getCredits` (`api-credit.prg`) — API de consulta com efeito colateral de escrita** (Financeiro,
    fora de escopo) — uma API documentada como "somente leitura" desfaz automaticamente uma
    reserva de crédito (`RUSERBX := "site"`) sem revisão humana; parece mais anomalia de design do
    que aprovação automática deliberada, mas muda estado financeiro sem gate
    (`docs-claude/business-rules/07a-contas-receber-liberacao-credito.md:433-444,501-505,626-628`).
81. **Aprovação fiscal de `regrastrib.prg` contornada por heurística de texto livre** (Catálogo,
    06b, fora de escopo) — existe um humano aprovando/rejeitando, mas ao aprovar o sistema tenta
    auto-aplicar a regra em `FICM_DTGRP` via correspondência de substring em texto livre
    (`apelido` contendo "COMPRA"/"INDUSTRIA"/"VAREJISTA" + um de 9 pares de UF hardcoded) — o
    próprio documento chama isso de "dívida técnica de alto risco": o gate existe, mas não revisa
    de fato a alíquota/MVA aplicada (`docs-claude/business-rules/06b-produto-servico-linha-fiscal.md:344-397`).

**Pendência não resolvida pela varredura**: a divergência de inventário físico (`EINV`/
`gan_wms.prg`, módulo Estoque) tem comparação sistema×contagem física confirmada, mas a Fase 2 não
determinou se o tratamento é ajuste automático ou aprovação manual — marcado
`[INFERÊNCIA]`/não confirmado, precisa de leitura dedicada de `gan_wms.prg` (~linhas 1800-4700)
antes de poder classificar como um 6º caso ou descartar
(`docs-claude/business-rules/03c-custo-medio-reserva-inventario.md:541-552`).

## Como rodar

Este ambiente de geração **não tinha Maven instalado**, então o build completo (`mvn`) não pôde
ser executado diretamente aqui. O código foi verificado de duas formas independentes:

1. **Classpath manual**: montado a partir de um repositório Maven local já presente na máquina
   (`~/.m2`), compilado com `javac`/`java` diretamente contra Spring Boot 3.3.4 / Spring Security
   6.3.3 / Hibernate 6 / Jakarta EE reais.
   - **Todos os 575 arquivos-fonte principais** (Cadastros + Estoque + Trocas e Devoluções +
     Catálogo de Produtos + Vendas/PDV/Comissões + Financeiro + Preços/Frete/Parâmetros +
     Integrações Externas/RH/Diversos + Lista de Casamento + Fiscal Saída + Fiscal Entrada/EDI)
     compilam sem erro.
   - **Os 1196 testes unitários passam de verdade** (105 de Cadastros + 30 de Estoque + 73 de
     Trocas e Devoluções + 80 de Catálogo de Produtos + 55 de Vendas/PDV/Comissões + 54 de
     Financeiro + 194 de Preços/Frete/Parâmetros + 247 de Integrações Externas/RH/Diversos + 86 de
     Lista de Casamento + 143 de Fiscal Saída + 118 de Fiscal Entrada/EDI) — não só compilam.
     Rodados via JUnit Platform Launcher (a mesma abordagem usada nas sessões anteriores deste
     projeto, na ausência de `mvn`).
   - Bugs reais pegos por essa verificação e corrigidos antes do commit:
     - `Set.of(...).contains(null)` lança `NullPointerException` em Java moderno (diferente de
       um `HashSet`) — `RegraElegibilidadeService` (Trocas) chamava isso diretamente com
       `motivoCodigo`/`ocorrenciaCodigo`, que são `null` numa ficha recém-aberta; corrigido com
       um helper `contem(Set, valor)` null-safe.
     - `"0000000000000"` (treze zeros) bate matematicamente no checksum EAN-13 padrão — um
       teste que replicava a exceção explícita do legado (`vdean2()`) pegou essa lacuna em
       `CodigoBarrasService`; corrigido com uma checagem explícita do valor, igual ao legado.
2. **`ApplicationContext` real, pela primeira vez neste projeto** (`GanCadastrosApplicationIT`,
   `@SpringBootTest`): sobe o Spring Boot completo contra H2 em memória, roda as 28 migrations
   Flyway de ponta a ponta e valida o mapeamento JPA de todas as entidades via Hibernate — a
   lacuna que os testes unitários (que instanciam serviços diretamente, sem Spring) nunca
   cobriram, listada como item pendente nesta mesma seção do README em levas anteriores. Isso
   imediatamente expôs **dois bugs estruturais reais**, presentes desde muito antes desta sessão,
   invisíveis a qualquer teste unitário puro:
   - **Escopo de component/entity/repository scan restrito a um módulo**: `@SpringBootApplication`
     em `GanCadastrosApplication` (pacote `br.com.fastshop.gan.cadastros`) varre por padrão só
     esse pacote e seus subpacotes. Como o projeto cresceu para onze módulos em pacotes irmãos,
     **nenhum bean de nenhum outro módulo seria registrado** se a aplicação fosse de fato
     executada — os `@Service`/`@RestController`/`@Entity`/`JpaRepository` de Estoque, Trocas,
     Fiscal Saída, Fiscal Entrada etc. existiriam apenas como classes compiladas, invisíveis ao
     Spring. Corrigido com `@ComponentScan`/`@EntityScan`/`@EnableJpaRepositories(basePackages =
     "br.com.fastshop.gan")` explícitos (ver Javadoc da classe).
   - **`BIGINT AUTO_INCREMENT PRIMARY KEY` não é sintaxe válida em H2 2.2.224 com
     `MODE=Oracle`** (o modo de compatibilidade usado deliberadamente no perfil de
     desenvolvimento, ver `application.yml`) — `AUTO_INCREMENT` é um coloquialismo do MySQL que
     H2 não reconhece nesse modo; a sintaxe portável (funciona com e sem `MODE=Oracle`,
     confirmado diretamente via `org.h2.tools.Shell`) é `GENERATED BY DEFAULT AS IDENTITY`. Esse
     era o padrão de chave primária usado em **27 dos 28 arquivos de migration** (48 ocorrências)
     — ou seja, toda vez que o schema foi "verificado" nas sessões anteriores, só o `javac`
     compilava; o Flyway nunca havia rodado de fato contra o H2 configurado. Corrigido
     mecanicamente nos 27 arquivos.
   - Com as duas correções, o contexto sobe e repositórios de módulos deliberadamente distantes
     do pacote `cadastros` (Estoque, Trocas, Fiscal Saída, Fiscal Entrada, Lista de Casamento,
     Assistência Técnica) respondem a consultas reais sem erro de mapeamento ou schema.
   - **`EntityPersistenceRoundTripIT`** vai um passo além: `findAll()` num banco vazio nunca
     executa um `INSERT`, então não pega problemas que só aparecem gravando de verdade. Este
     teste persiste e relê uma instância real de nove entidades de oito módulos deliberadamente
     distantes — `Pessoa` (Cadastros), `Produto` (Estoque, chave composta `@EmbeddedId`),
     `ListaCasamento` (identity column), `Troca` (Trocas, enums + `@Embedded` + FK obrigatória
     para `Empresa`), `NotaFiscalEntrada` (Fiscal Entrada, enum), `TituloReceber` (Financeiro,
     valores monetários negativos), `CodigoBarras` (Catálogo, FK obrigatória para `Produto`),
     `NormaInterna` (Normativos, `@ElementCollection`/`@Embeddable` em lista ordenada) e
     `CampanhaGarantia` (CRM, enum) — cobrindo os padrões de mapeamento mais arriscados de
     quebrar silenciosamente. Passa limpo depois das duas correções acima; nenhuma entidade
     adicional revelou problema novo, o que é evidência de que os dois bugs eram sistêmicos
     (afetavam o projeto inteiro), não específicos de um módulo.
   - **Primeira cobertura de repositório com queries customizadas** (`EstoqueRepositoryIT`,
     `ReservaEstoqueRepositoryIT`, `ContadorSequenciaRepositoryIT`, `ParametroFilialRepositoryIT`,
     `VigenciaComissaoMistaRepositoryIT`, `DevolucaoParcialRepositoryIT`,
     `NumeroSerieTrocaRepositoryIT`) — os 7 repositórios do projeto com `@Query`/`@Lock` explícito
     (chave composta via join de `@ManyToOne` em cascata, `coalesce` para "nenhum resultado",
     `PESSIMISTIC_WRITE`, `Pageable` para pegar só o registro mais recente, exclusão da própria
     ficha/de fichas finalizadas) não tinham nenhum teste que passasse pelo tradutor JPQL→SQL real
     do Hibernate — um erro de sintaxe JPQL ou de nome de propriedade só aparece em tempo de
     execução, nunca em `javac`. Usam `@SpringBootTest(classes = GanCadastrosApplication.class)`
     (não `@DataJpaTest`: a slice de teste do Spring Boot falha ao subir só os beans JPA quando o
     `@ComponentScan` do projeto está em `GanCadastrosApplication`, fora do pacote de cada
     repositório — `@DataJpaTest` tentava instanciar a configuração de Spring Security completa e
     quebrava por falta de `AuthenticationConfiguration`).
   - **Primeira cobertura da cadeia de filtros do Spring Security** (`SecurityConfigIT`,
     `@SpringBootTest` + `@AutoConfigureMockMvc`, 58 casos) — 47 controllers e nenhum teste
     exercitava `SecurityConfig` de verdade antes disso (só os testes de unidade dos serviços, que
     nunca passam pelo `SecurityFilterChain`). Gera um JWT real por papel (via `JwtService`,
     persistindo um `Usuario` de teste por grupo) e bate em uma rota representativa de cada uma das
     ~24 regras de `requestMatchers(...)`, na mesma ordem em que aparecem no arquivo — não valida o
     corpo/sucesso de negócio de cada endpoint (isso é o item de `@WebMvcTest` por controller ainda
     pendente em "Próximos passos"), só que a regra de papel/autenticação certa está em vigor.
     Achou um bug real: sem `AuthenticationEntryPoint` explícito, o Spring Security usa o padrão
     implícito (`Http403ForbiddenEntryPoint`) e uma requisição **sem token nenhum** também virava
     403, igual a "autenticado mas sem papel" — misturando os dois casos que a API precisa
     distinguir (401 vs. 403). Corrigido em `SecurityConfig` com
     `exceptionHandling().authenticationEntryPoint(new HttpStatusEntryPoint(UNAUTHORIZED))`.
   - **Segunda leva de round-trip** (`EntityPersistenceRoundTripLote2IT`, 10 casos) — mais 9
     entidades (`FichaTecnica`, `PedidoDevolucaoCompra`, `Marcacao`, `Fabricante`, `ReguaValor`,
     `NotaFiscalSaida`, `FichaHomologacao`, `PrecoCelular`, `LiberacaoCredito`,
     `LogAlteracaoCliente`) em 8 módulos/submódulos que a primeira leva não tocava — de novo
     priorizando o mapeamento mais arriscado de cada um: `@EmbeddedId` de 4 campos
     (`PrecoCelular.Chave`), chave natural não gerada (`Fabricante`), `@Version`/optimistic lock
     (`FichaTecnica`), enum duplo com `@UniqueConstraint` (`NotaFiscalSaida`). Passou de primeira —
     evidência adicional (junto com a leva 1 e os 7 repositórios com `@Query`) de que os dois bugs
     estruturais já descritos acima eram sistêmicos e não sobrou nenhum outro do mesmo tipo.
   - **Primeira leva de testes de comportamento de controller** (`CadastrosControllerIT`,
     `@SpringBootTest` + `@AutoConfigureMockMvc`, 14 casos) — cobre `AutenticacaoController`,
     `CepController`, `PessoaController` e `UsuarioController`; nenhum dos 47 controllers do
     projeto tinha teste batendo no endpoint real antes disso (só unitários de serviço, que nunca
     passam pelo `DispatcherServlet`/binding/validação). Cada caso bate no endpoint via `MockMvc` e
     relê via repositório numa chamada separada, em vez de confiar na resposta HTTP — foi essa
     releitura que achou um bug real: `PessoaController.bloquear`/`desbloquear` buscavam a
     `Pessoa` via `PessoaService.buscarPorCodigo` (não-`@Transactional`, retorna entidade já
     desanexada, já que `spring.jpa.open-in-view=false`) e mutavam o objeto em memória sem nenhum
     `save` explícito — a API respondia 200 com o corpo "certo", mas o bloqueio nunca era gravado
     no banco. Corrigido movendo a transação para dois novos métodos `@Transactional` em
     `PessoaService` (`bloquear`/`desbloquear`, busca+mutação+`save` na mesma transação), com o
     controller agora só orquestrando a chamada.
   - **Correção de metodologia nos dois testes de regressão acima**: a primeira versão desses dois
     testes rodava sob o `@Transactional` da própria classe de teste — como a propagação padrão é
     `REQUIRED`, a chamada HTTP e a releitura via repositório entravam na mesma transação física já
     aberta pelo teste, então a entidade nunca ficava de fato desanexada e o dirty-checking do
     Hibernate mascarava a ausência do `save` explícito. Confirmado empiricamente revertendo a
     correção acima e rodando os testes de novo: **os dois continuavam passando** mesmo contra o
     código com bug — provando que a primeira versão não testava nada. Corrigido fazendo os dois
     testes encerrarem a transação de teste antes da chamada HTTP
     (`TestTransaction.end()`/`.start()`) e reabrirem uma nova só para a releitura, reproduzindo de
     verdade a fronteira entre transações separadas que existe em produção — com isso, os dois
     testes passaram a falhar contra o código com bug (confirmado) e voltaram a passar depois da
     correção. Ver Javadoc de `bloquearPersisteOBloqueioDeVerdade` para o raciocínio completo.
   - **Segunda leva de controller** (`EstoqueControllerIT`, 9 casos) — cobre `EstoqueController`,
     `ProdutoController`, `ReservaController`, já usando a metodologia corrigida acima para o teste
     de `liberar` reserva. Isso achou um segundo bug real, da mesma família do de
     `PessoaController` mas com sintoma diferente: `ReservaController.liberar` buscava a
     `ReservaEstoque` via `findById` (fora de transação, entidade desanexada) e chamava
     `ReservaEstoqueService#liberar`, que acessa `reserva.getEstoque()` — uma associação
     `@ManyToOne(fetch = LAZY)`. Como o proxy lazy fica preso à sessão original (já fechada), isso
     lançava `LazyInitializationException` (HTTP 500) sempre que alguém tentasse liberar uma
     reserva pela API — não um caso raro, o caminho principal do endpoint. Corrigido com o mesmo
     padrão: novo método `ReservaEstoqueService#liberarPorId` (`@Transactional`,
     busca+liberação na mesma transação), controller só chama ele.
   - **Terceira leva de round-trip** (`EntityPersistenceRoundTripLote3IT`, 11 casos) — mais 11
     entidades (`Cidade`, `OperadoraCelular`, `ObjetoPostal`, `ControleIcmsSt`,
     `ItemListaCasamento`, `RegistroStatusAf`, `PlanoCelular`, `TabelaPrecoItem`, `OrdemColeta`,
     `SaldoPontosVendedor`, `LiberacaoTac`) em 11 módulos/submódulos ainda sem round-trip — chave
     natural não gerada em duas variantes, `@EmbeddedId` de 2 campos (distinto do de 4 campos já
     coberto na leva 2), FK obrigatória em cascata de dois níveis (`ItemListaCasamento` →
     `ListaCasamento`; `OrdemColeta` → `Troca` → `Empresa`). Passou de primeira.
   - **Auditoria dedicada dos 47 controllers, delegada a agentes em paralelo (6 lotes)**: usando o
     padrão de bug confirmado em `PessoaController`/`ReservaController` (entidade buscada fora de
     transação, depois mutada/dereferenciada numa chamada de serviço sem `@Transactional`+`save`
     cobrindo as duas etapas) como critério, uma varredura dos 47 controllers encontrou mais 4
     casos confirmados do mesmo padrão (todos corrigidos e com teste de regressão nesta leva,
     usando `TestTransaction.end()`/`.start()` para reproduzir de verdade a fronteira entre
     transações separadas — sem isso os "testes de regressão" passariam mesmo contra o código com
     bug, como já tinha acontecido uma vez nesta sessão):
     - **`NormaInternaController` — todo endpoint, inclusive um `GET` simples** — `NormaResponse`
       sempre lê `norma.getAprovadores()`, uma `@ElementCollection` que era LAZY por padrão;
       `AprovacaoNormaService` também mexe direto nessa coleção (`.clear()`/`.add()`/`.stream()`)
       sem nenhum `@Transactional`. Corrigido tornando a coleção `fetch = EAGER` em
       `NormaInterna` (pequena por natureza, no máximo 7 itens — não é o mesmo risco de N+1 que
       seria numa coleção grande). Teste: `NormaInternaControllerIT`, 2 casos.
     - **`OcorrenciaArquivoFreteController.contarPorNf`** — acessa `ocorrencia.getArquivo()`
       (`@ManyToOne` LAZY) sem nenhum `@Transactional` no pacote `diversos/edifrete`, no caminho
       normal, não só em borda. Corrigido com `@Transactional(readOnly = true)` em
       `ContagemOcorrenciaService#contarPorNf`.
     - **`OrdemColetaController.cancelar`** — acessa `ordem.getTroca()` (`@ManyToOne` LAZY) sobre
       uma ordem buscada fora de transação. Corrigido com `OrdemColetaService#cancelarPorId`
       (busca+cancela na mesma transação, mesmo padrão de `ReservaEstoqueService#liberarPorId`).
     - **`TrocaController.adicionarItem`/`capturarNumeroSerie`** — acessam
       `troca.getItens()`/`getNumerosSerie()` (`@OneToMany` LAZY) sobre uma ficha buscada fora de
       transação. Corrigidos com `TrocaService#adicionarItemPorId`/`capturarNumeroSeriePorId`.
       Teste (cobre os dois mais o de `OrdemColetaController.cancelar` acima):
       `TrocaControllerIT`, 3 casos.
     - Um quinto achado (`EstoqueController.registrarMovimento`, mensagem de erro de saldo
       negativo acessando `estoque.getProduto().getId()`/`estoque.getEmpresa().getId()`) foi
       investigado e **não confirmado** — `getId()` num proxy do Hibernate não dispara
       inicialização (o identificador já é conhecido na criação do proxy), então esse acesso
       específico é seguro mesmo com a entidade desanexada; comprovado por teste dedicado
       (`EstoqueControllerIT`, +1 caso) que quebra a transação de verdade e mesmo assim passa. Um
       sexto achado, de baixa confiança pela própria auditoria (`RegistroStatusAfController`, só
       `item.getLista().getId()`), não foi investigado — mesmo raciocínio de ID-only access,
       provavelmente seguro pelo mesmo motivo.
     - Todos os 47 controllers foram classificados: 6 com achado (5 confirmados e corrigidos, 1
       investigado e descartado), 21 limpos (mutação sempre salva explicitamente, ou serviço já
       `@Transactional` com busca+mutação+`save` juntos), 20 sem risco (sem entidade cruzando a
       fronteira do controller, ou só criação/leitura pura).
   - **Primeiro lote de testes de comportamento de negócio** (`FinanceiroControllerIT`, 6 casos) —
     cobre `AlcadaCreditoController`/`TituloReceberController`, já confirmados limpos quanto ao
     padrão de bug acima pela auditoria; o foco aqui é regra de negócio (cálculo de alçada,
     elegibilidade de crédito, liberação). Achou um **sétimo bug real**, de natureza diferente dos
     seis anteriores — não é entidade desanexada, é ordenação de flush do Hibernate:
     `LiberacaoCreditoService#liberar` fazia `delete` da liberação anterior seguido de `save` da
     nova, ambas com a mesma chave única (`empresa+filial+numero_documento+serie`), sem nenhum
     flush explícito entre as duas — o Hibernate agrupa ações por tipo dentro do mesmo flush
     (`ActionQueue`) e executa **inserts antes de deletes** por padrão, então o INSERT da nova
     liberação colidia com a linha antiga ainda não apagada, lançando
     `DataIntegrityViolationException` (unique constraint) toda vez que alguém re-liberava um
     crédito já liberado antes — justamente o caso de uso central documentado no Javadoc do
     método. Corrigido com um `repository.flush()` explícito logo depois do `delete`.
   - **Segundo lote de testes de comportamento de negócio** (`TrocaControllerBehaviorIT`, 6
     casos) — abertura de ficha, aprovação automática de devolução no ato da entrega, aprovação
     por alçada (gerente dentro/fora da janela de dias, dupla aprovação), finalização. Módulo já
     confirmado limpo quanto ao padrão de entidade desanexada pela auditoria; passou de primeira.
   - **Terceiro lote de testes de comportamento de negócio** (`ListaCasamentoControllerIT`, 13
     casos) — cobre `ListaCasamentoController` (validação de cadastro: CPFs iguais, noivo/noiva já
     com lista em aberto, data fora do limite de dias, cálculo de `BDTENCERRA`) e
     `ItemListaCasamentoController` (validar AF de item livre/já retirado, efetivar AF com
     persistência real, bloqueio de produto fora de linha sem pack com mensagem específica,
     cancelamento de AF pelos noivos, validação de devolução com filial desativada/NF não
     aprovada). Módulo confirmado limpo quanto ao padrão de entidade desanexada: a única leitura da
     associação lazy `ItemListaCasamento#lista` em todo o módulo é em
     `RegistroStatusAfController`, e só via `.getId()` (seguro pela otimização de proxy do
     Hibernate) — `AutorizacaoFaturamentoService`/`EfetivacaoAfService` nunca a tocam. Passou de
     primeira, sem `TestTransaction`.
   - **Quarto lote de testes de comportamento de negócio** (`FiscalEntradaControllerIT`, 11
     casos) — cobre `SaldoTerceiroController` (recálculo de saldo de terceiros somando
     entradas/subtraindo saídas, inversão de VES a partir de TFUNC) e `ControleIcmsStController`
     (confirmação de recolhimento com criação/atualização real, bloqueio de registro já
     contabilizado, geração de GARE só após pago, contabilização, dupla contabilização, importação
     em lote de registro inexistente). Nenhuma das duas entidades tem associação lazy
     (`SaldoTerceiro` é um record calculado em memória; `ControleIcmsSt` só tem colunas escalares),
     então não há risco do padrão de entidade desanexada. Achado incidental (não é bug, comportamento
     confirmado e documentado no teste): `@NotEmpty` num parâmetro `@RequestBody` sem `@Valid`/
     `@Validated` diretamente no parâmetro ainda é validado pelo suporte nativo de validação de
     método do Spring Framework 6.1+ (`HandlerMethodValidationException`, HTTP 400) — mecanismo
     diferente do `MethodArgumentNotValidException`/`RegraNegocioException` (HTTP 400/422) usado no
     resto do projeto, mas funciona sem precisar de `@Validated` na classe do controller.
   - **Ampliação do mesmo arquivo para `PisCofinsEntradaController`** (7 casos) — cobre a cascata
     de fallback de 8 combinações de curinga (`RetCST_PIS_COFINS_Entradas()`): bloqueio antecipado
     por matéria-prima/bem com redução de base negativa ou nota de bonificação (não consulta a
     tabela), ausência total de regra cai no padrão (CST 70), regra exata na tabela, cascata até o
     curinga totalmente genérico (`TT/TT/TT`) quando nada mais específico casa, reclassificação de
     CST para devolução em filial Bloco K (`01→50`, `04`/`06→70`) sobreposta ao resultado da
     tabela, e cadastro de regra nova com persistência real. `RegraPiscoent` também não tem
     nenhuma associação — mesma justificativa de ausência de risco do padrão de entidade
     desanexada.
   - **`DiversosControllerIT`** (9 casos) — cobre `FabricanteController` (resolução de nome por
     código de produto, achado/não achado) e `ObjetoPostalController` (cadastro de objeto postal
     novo vs. atualização de validade de um já cadastrado-e-disponível vs. ignorado quando já em
     uso, reserva do objeto disponível mais antigo por romaneio, cancelamento que limpa só os
     campos de uso mantendo o pré-cadastro). Um dos casos
     (`reservarRomaneioSemObjetoDisponivelRetorna422ENaoReservaNadaDoRomaneio`) precisou de
     `TestTransaction` para verificar de verdade a atomicidade documentada no Javadoc de
     `ReservaObjetoPostalService` (se qualquer NF do romaneio falhar, TODAS as reservas já feitas
     na mesma chamada são desfeitas) — sob `@Transactional` de classe simples, a chamada do
     controller entraria na mesma transação física do teste e uma releitura veria o estado mutado
     em memória mesmo sem rollback físico ainda ter ocorrido, mascarando o teste (mesma classe de
     armadilha documentada acima). `Fabricante`/`ObjetoPostal` não têm nenhuma associação.
   - **Ampliação do mesmo arquivo para `OperadoraCelularController`** (2 casos) — cálculo de
     markdown de comissão pós-pago a partir da margem cadastrada, e erro quando a operadora não
     está cadastrada. `OperadoraCelular` também não tem nenhuma associação; a própria classe de
     serviço já documenta a consolidação deliberada de um cálculo que o legado duplicava em 5
     pontos independentes de `lib_m1.prg`.
   - **`CrmControllerIT`** (13 casos) — cobre `CampanhaGarantiaController` (elegibilidade de
     registro por status+tipo de documento, busca por certificado, expiração automática de
     vigência com persistência real) e `FiltroExtracaoController`. Os 6 casos de
     `FiltroExtracaoController` servem de teste de regressão para 3 dos bugs estruturais que a
     Fase 2 encontrou em `extdados.prg` e que `FiltroExtracaoService` já corrige por desenho (ver
     Javadoc da classe): canal `AUTOMACAO` agora é selecionável (Bug 1), a lógica do filtro
     "Pesquisas Anteriores"/`LISTAR` não está mais invertida — descarta corretamente quem está
     *fora* do período, não dentro (Bug 2) —, e todo descarte sempre produz um motivo (Bug 6).
     Nenhuma das entidades (`CampanhaGarantia` sem associação; o motor de `FiltroExtracaoController`
     nem toca o banco) tem risco do padrão de entidade desanexada.
   - **`CatalogoControllerIT`** (19 casos) — cobre os três controllers do Catálogo que ainda não
     tinham nenhum teste de `MockMvc`: `CodigoBarrasController` (checksum EAN-13 correto vs.
     inválido, "0000000000000" rejeitado, duplicidade checada nas duas direções — EAN já usado por
     outro produto e produto já com outro EAN), `CadastroProdutoValidacaoController` (payload
     completo sem violações, payload vazio com múltiplas violações, e 3 regras cruzadas
     específicas: 0013 substituto obrigatório, 0104 importado-sob-encomenda × nacionalidade
     nacional, 0108 excesso de caixas master) e `ProdutoCicloVidaController` (marcar/reverter fora
     de linha, reativar substituído sem alterar fora de linha, bloqueio de pedido antecipado
     ligando/desligando por status EDI). Nenhum risco do padrão de entidade desanexada: `Produto`
     não tem nenhuma associação, e `ProdutoService#buscar` sempre retorna a entidade já totalmente
     carregada — mesmo raciocínio que já descartou `EstoqueController`. Um erro de cálculo manual
     do dígito verificador EAN-13 foi pego e corrigido antes mesmo de compilar (não é um bug do
     código de produção, foi um erro na escrita do teste). Todos os 19 passaram de primeira depois
     da correção.
   - **`PontosVendedorControllerIT`** (7 casos) e **`PontoTacControllerIT`** (9 casos) — fecham o
     módulo RH. O primeiro cobre `PontosVendedorController` (consulta com extrato zerado sem
     persistir nada, lançamento de ganho, débito com saldo suficiente/insuficiente, baixa manual
     tratada como o mesmo débito comum) e serve de regressão para a correção estrutural
     documentada em `PontosVendedorService`: o legado tinha dois caminhos de débito de pontos, um
     com gate de saldo incompleto e outro sem gate nenhum, ambos capazes de deixar o saldo
     negativo — unificados aqui num único método que sempre valida saldo antes de debitar. O
     segundo cobre os 5 endpoints de `PontoTacController` (verificação de acesso liberado/bloqueado
     por afastamento, importação de marcação por inserção/exclusão, autoliberação e liberação por
     gerente de hora extra — incluindo o caso sem papel de gerente retornando 403 —, expurgo de
     marcações com mais de 30 dias) focando na integração HTTP (montagem das consultas aos 5
     repositórios envolvidos, mapeamento de resposta) já que cada serviço do motor de TAC
     (`AcessoTacService`, `ConsistenciaPontoService`, `SujeitoTacService`,
     `ImportacaoMarcacaoService`, `LiberacaoHeService`, `ExpurgoMarcacaoService`) já tem teste
     unitário dedicado. Nenhuma entidade do módulo RH tem associação.
   - **`ComissoesControllerIT`** (14 casos) — fecha o módulo Vendas/PDV/Comissões, cobrindo
     `ComisProdController` (cascata `ComisProd()` já tem teste unitário dedicado com régua
     mockada, `ComisProdServiceTest`, então aqui só 3 casos de integração HTTP real: regra M1 sem
     nenhuma régua, uma regra dependente de régua com dado em banco de verdade, e propagação do
     fail-fast de régua ausente como 422), `ComissaoMistaController` (cálculo do ciclo de apuração
     antes/depois do dia 24, percentual por categoria com/sem vigência cadastrada, acréscimo por
     teto de faturamento excedido/dentro do limite) e `ReguaController` (consulta com/sem régua
     cadastrada, `PUT` substituindo todos os valores anteriores, lista vazia rejeitada por bean
     validation antes mesmo de chegar ao serviço, e a matriz de papel — só gerente pode gravar).
     Achado de metodologia documentado no próprio arquivo de teste: `ReguaService` mantém um cache
     em memória (`ConcurrentHashMap`, sem TTL por padrão) num bean singleton que sobrevive ao
     rollback de `@Transactional` de cada teste e é compartilhado por toda a execução da JVM — os
     testes usam chaves de régua exclusivas e nunca reaproveitadas com valores diferentes, para não
     ficar refém de estado deixado por outro teste.
   - **`AssistenciaTecnicaControllerIT`** (16 casos) — fecha o módulo Assistência Técnica, cobrindo
     `FichaTecnicaController` (criação, duplicidade de série ativa, série "fake" rejeitada,
     triagem/retriagem com e sem permissão, motivo em branco rejeitado por bean validation,
     orçamento lançado e aprovado, arquivamento e recuperação restaurando o penúltimo par
     evento/status do histórico, log em ordem decrescente) e `PedidoDevolucaoCompraController`
     (criação com itens, vínculo com ficha técnica, fechamento que arquiva de verdade a ficha
     vinculada com o evento correto, fechamento duplicado rejeitado). Cada serviço do módulo já
     tinha teste unitário dedicado (com dependências mockadas), então o foco aqui é o ciclo de
     vida via HTTP real — e foi justamente essa diferença que expôs um **8º bug real**: qualquer
     criação de ficha técnica pela API quebrava sempre, porque `CriacaoFichaService.criar()`
     chamava `GeraLogAtService.registrarEvento` para gravar o primeiro log **antes** de salvar a
     ficha pela primeira vez — a ficha ainda transiente (sem id) fazia o Hibernate rejeitar a
     consulta do último log com `TransientObjectException`, e mesmo contornando isso a linha de
     log tem uma FK `NOT NULL` para a ficha, que ainda não existia. Nenhum teste anterior pegava
     isso porque `CriacaoFichaServiceTest` mocka `GeraLogAtService` inteiro — o mock nunca executa
     a query real contra um id transiente. Corrigido salvando a ficha antes da primeira chamada a
     `registrarEvento` (e salvando de novo depois, já que o método só atualiza o status em
     memória). Verificado empiricamente: reverter a correção faz 11 dos 16 casos falharem
     exatamente como antes.
   - **Ampliação de `FiscalEntradaControllerIT` para `ImportacaoRpsController`** (7 casos) —
     fecha o módulo Fiscal Entrada/EDI. Cobre a importação de linha de retorno de RPS/NFS-e
     (inscrição municipal/RPS não encontrados rejeitados, cancelamento disparado só na primeira
     vez que a nota chega cancelada, nota válida grava número+data) e a contabilização pós-
     importação (nota não contabilizada com NFS-e indica que deve contabilizar, status de
     transição "4" indica aguardando envio de cancelamento). `ImportacaoRpsService`/
     `NfseContabilizacaoService` já tinham teste unitário dedicado; aqui o foco é a integração
     HTTP. Nenhum risco do padrão de entidade desanexada — os resultados são records calculados
     em memória, sem nenhuma entidade envolvida.
   - **`HomologacaoCodigoBarrasControllerIT`** (12 casos) e **`RegistroStatusAfControllerIT`**
     (3 casos) — fecham o módulo Lista de Casamento (homologação/integração), e com ele os 47
     controllers do projeto ganham a última peça de cobertura de comportamento pendente nessa
     frente. O primeiro cobre `FichaHomologacaoController` (aprovação paralela por tipo — não
     sequencial, replicando o legado —, bloqueio por MDM ativo, campos obrigatórios não
     preenchidos, aprovação contábil registrando o incentivo "MP do Bem", segunda aprovação do
     mesmo tipo não sobrescreve a primeira) e `RegistroCodigoBarrasController` (cadastro com
     persistência real, bloqueio por MDM ativo, duplicidade de produto, precedência do EAN Fast
     Shop sobre o comercial quando divergem, resolução de EAN para pedido de compra vs. venda
     normal). O segundo fecha `RegistroStatusAfController` — o único ponto do projeto inteiro que
     acessa `item.getLista().getId()` sobre uma associação lazy, a "6ª achado, de baixa confiança"
     da auditoria de 47 controllers, nunca corrigido porque a análise estática já indicava que
     acesso a `.getId()` de um proxy não dispara `LazyInitializationException`. Em vez de deixar
     essa conclusão só na auditoria, o teste usa `TestTransaction` para forçar uma fronteira de
     transação real entre a leitura do item e a chamada do controller e comprova empiricamente que
     o raciocínio estava certo — não há mais nenhum achado da auditoria original sem confirmação
     direta por teste. Nenhuma das quatro entidades do módulo (`FichaHomologacao`/
     `RegistroCodigoBarras`/`RegistroStatusAf`, e `ItemListaCasamento` já coberta antes) precisou
     de `TestTransaction` fora desse único caso.
   - **`ParametrosControllerIT`** (28 casos) — fecha o módulo Preços/Frete/Parâmetros, cobrindo os
     9 controllers que ainda não tinham teste de `MockMvc`: `CfopController` (determinação de CFOP
     de venda interna com/sem substituição tributária, determinação por tabela de decisão
     configurável de sufixo, ausência de sufixo cadastrado retornando 422, cadastro de sufixo),
     `FeriadoController` (feriado nacional fixo reconhecido mesmo sem nenhum cadastro em banco,
     data comum retornando falso, dia útil nunca cai em fim de semana), `FreteController`
     (determinação de tipo de transporte, decisão de cobrança, cálculo de frete por pedido com
     tabela cadastrada/ausente), `ParametroFilialController`, `PrazoRemessaController` (filial sem
     cadastro cai no padrão de 5 dias, filial cadastrada retorna o prazo do dia da semana correto),
     `FaturaFreteTransportadoraController` (validação de cabeçalho, reconciliação de totais
     sempre pelo maior valor, rateio proporcional com a última nota absorvendo o resíduo de
     arredondamento, efetivação idempotente — primeira chamada gera título e retorna `true`,
     chamadas seguintes retornam `false`), `PlanoCelularController` (importação de plano com
     operadora cadastrada persistindo de verdade, operadora não cadastrada rejeitada, esgotamento
     de rebate sem nenhum preço vinculado não falha) e `TabelaPrecoItemController` (recálculo com
     persistência real, item inexistente, listagem por tabela). Todos os serviços de negócio
     envolvidos já tinham teste unitário dedicado (o módulo é o mais coberto do projeto nesse
     nível), então o foco foi só a integração HTTP. Dois erros pegos na escrita do próprio teste,
     não no código de produção: um código de transportadora de 7 caracteres estourando a coluna
     `VARCHAR(6)`, e uma data de vencimento fixa que ficou no passado por causa da duração da
     sessão — ambos corrigidos antes de rodar pela primeira vez com sucesso. Nenhuma das entidades
     do módulo tem associação.
   - **`OcorrenciaArquivoFreteControllerIT`** (2 casos) e **`FiscalSaidaControllerIT`** (8 casos) —
     fecham os últimos 2 dos 47 controllers do projeto, alcançando **cobertura de comportamento em
     100% dos controllers**. O primeiro serve de regressão do bug real já documentado em
     `ContagemOcorrenciaService` (entidade desanexada, mesma família do de `ReservaController`), com
     `TestTransaction` para forçar a fronteira de transação real entre a criação dos dados e a
     chamada do controller. O segundo cobre `DecisaoCanalEmissaoService`/`IsContribuinteService` —
     ambos já têm teste unitário dedicado com todas as combinações de regra, então o foco aqui é só
     o wiring HTTP (autorização por papel, 400/422/403, serialização do enum `CanalEmissaoFiscal`);
     não há entidade envolvida, é cálculo puro.
   - **Bug de metodologia de teste encontrado ao rodar a suíte completa** (não no código de
     produção): o teste de `RegistroStatusAfController` que usa `TestTransaction` (leva de Lista de
     Casamento, `8c4b2cf`) fazia o `delete` de limpeza depois de um `TestTransaction.start()` sem
     chamar `flagForCommit()` de novo — como `start()` sempre abre a transação com a disposição
     padrão (rollback), o delete de limpeza era desfeito no rollback automático de fim de teste, e o
     registro inserido (esse sim comitado, pelo `flagForCommit()` original) ficava órfão no banco
     para o resto da suíte. Isolado, o teste sempre passava; rodando a suíte completa com os dois
     controllers novos acima, a ordem de descoberta de classes mudou o suficiente para o id
     auto-gerado do item de teste colidir com um valor literal usado por outro método da mesma
     classe (`pendentesRetornaApenasOsAindaNaoEnviados`), causando uma falha visível. Corrigido
     replicando o padrão já usado em `TrocaControllerIT`/`CadastrosControllerIT`/
     `EstoqueControllerIT`/`DiversosControllerIT`/`NormaInternaControllerIT`: todo bloco de limpeza
     com `TestTransaction` precisa terminar com `flagForCommit()` + `end()`, não só o `start()`
     inicial. Aplicado também ao `OcorrenciaArquivoFreteControllerIT` novo acima, que tinha a mesma
     lacuna. Suíte completa voltou a passar 100% depois da correção.
3. **Confirmação independente**: um `target/surefire-reports/` de uma execução real de `mvn test`
   (feita fora desta sessão, provavelmente pelo usuário num ambiente com Maven) foi encontrado no
   projeto, cobrindo os 24 testes originais de Cadastros — **0 falhas**, batendo exatamente com a
   verificação manual. Como essa execução cobria só o módulo Cadastros (isolado, sem os outros dez
   módulos ainda existirem), ela não tinha como expor o bug de escopo de scan — só um teste que
   efetivamente carrega beans de módulos irmãos, como `GanCadastrosApplicationIT`, o faria.

```bash
mvn clean test        # roda os testes (perfil H2 em memória, sem precisar de banco externo)
mvn spring-boot:run   # sobe a API em http://localhost:8080 (Swagger em /swagger-ui.html)
```

Para conectar num PostgreSQL real:

```bash
export SPRING_PROFILES_ACTIVE=postgres
export GAN_DB_URL=jdbc:postgresql://host:5432/banco
export GAN_DB_USER=...
export GAN_DB_PASSWORD=...
export GAN_JWT_SECRET=...   # gerar um segredo real, nunca usar o valor de dev do application.yml
mvn spring-boot:run
```

**Validado empiricamente contra um PostgreSQL 17 real** (não só teoria de portabilidade): as
mesmas 29 migrations de `db/migration/` — sem nenhuma pasta separada, a sintaxe já é ANSI-padrão
(`BIGINT GENERATED BY DEFAULT AS IDENTITY`, `VARCHAR`, `DATE`, `TIMESTAMP`, `DECIMAL`, `BOOLEAN`) —
aplicaram de primeira, o Hibernate validou o mapeamento das 64 entidades sem erro, e os 32 testes
de integração que fazem persistência real (`GanCadastrosApplicationIT` + as 3 levas de
`EntityPersistenceRoundTripIT`) passaram rodando com `SPRING_PROFILES_ACTIVE=postgres` de verdade.
Achado real nessa validação: o Flyway 10.x (usado pelo Spring Boot 3.3.4) separou o suporte a cada
banco num módulo próprio — sem a dependência `org.flywaydb:flyway-database-postgresql` (adicionada
ao `pom.xml`), a subida falha com `FlywayException: Unsupported Database: PostgreSQL`. O antigo
perfil `oracle` (nunca chegou a ser validado contra um Oracle real, e a pasta
`db/migration-oracle/` nunca foi escrita) foi removido — o projeto não tem mais alvo Oracle,
só H2 (dev/teste) e PostgreSQL (produção).

## Próximos passos sugeridos

1. Resolver as 81 decisões de design listadas acima com o time de negócio.
2. Expandir a cobertura de integração além de `GanCadastrosApplicationIT` (contexto completo +
   Flyway + mapeamento JPA), as 3 levas de `EntityPersistenceRoundTripIT`/`...Lote2IT`/`...Lote3IT`
   (persiste/relê 29 entidades reais em módulos/submódulos distantes ao todo), os 7 testes de
   repositório com query customizada, `SecurityConfigIT` (matriz de autorização completa, 58
   casos) e os testes de comportamento de controller (`CadastrosControllerIT`,
   `EstoqueControllerIT`, `NormaInternaControllerIT`, `TrocaControllerIT`,
   `TrocaControllerBehaviorIT`, `FinanceiroControllerIT`, `ListaCasamentoControllerIT`,
   `FiscalEntradaControllerIT`, `DiversosControllerIT`, `CrmControllerIT`, `CatalogoControllerIT`,
   `PontosVendedorControllerIT`, `PontoTacControllerIT`, `ComissoesControllerIT`,
   `AssistenciaTecnicaControllerIT`, `HomologacaoCodigoBarrasControllerIT`,
   `RegistroStatusAfControllerIT`, `ParametrosControllerIT`, `OcorrenciaArquivoFreteControllerIT`,
   `FiscalSaidaControllerIT` — 221 casos, **47 de 47 controllers cobertos**; ver "Como rodar", item
   2) — juntas, pegaram os dois bugs estruturais, o bug de
   401/403, e **8 bugs reais** (6 de
   mutação/leitura sem transação — bloqueio de cliente não persistido, liberação de reserva de
   estoque, aprovação de normativo quebrando em qualquer chamada, contagem de ocorrência
   EDI-frete, cancelamento de ordem de coleta, adicionar item/capturar série numa ficha de troca —
   mais 1 de ordenação de flush do Hibernate ao re-liberar um crédito, mais 1 de ordem de chamadas
   entre serviços: criar uma ficha técnica sempre quebrava porque o primeiro log era gravado antes
   da ficha ganhar um id) — todos descritos em "Como rodar". Uma auditoria dedicada dos 47
   controllers (6 agentes em paralelo) já varreu 100% deles contra o padrão de entidade
   desanexada: 5 achados confirmados e corrigidos, 1 investigado e descartado (seguro por
   ID-only-proxy-access), 21 limpos, 20 sem risco — não há mais nenhum caso conhecido desse
   padrão específico pendente (o 8º bug é de uma classe diferente, não de entidade desanexada — ver
   item acima). **Os 47 controllers do projeto agora têm teste de comportamento de negócio**
   (corpo/resposta, regras de validação, casos de sucesso e erro específicos de cada domínio) — não
   sobra nenhum controller sem `MockMvc`. Ainda falta: round-trip para o restante das dezenas de
   entidades do projeto (29 de ~64 cobertas hoje); as queries customizadas dos repositórios, a
   matriz de papéis, e a
   varredura de bugs de transação/entidade-desanexada em controllers já estão cobertas.
3. Considerar renomear o artefato Maven (hoje `gan-cadastros`) para algo mais genérico
   (`gan-web`?), já que o projeto cresceu além do módulo Cadastros — adiado para não causar
   churn desnecessário enquanto o projeto ainda está em fase de prova de conceito.
4. Módulo Fiscal Saída (02a-02d) agora cobre o núcleo de emissão, cálculo tributário e
   cancelamento — o que resta dele (montagem/transmissão real de XML, layouts municipais de
   NFS-e, retorno assíncrono SEFAZ, IBS/CBS) está deliberadamente fora por exigir leitura
   dedicada ou depender de código externo (Karaf), não por ser "próximo candidato" — ver
   "Deliberadamente fora desta primeira versão" na seção do módulo. Módulo Fiscal Entrada/EDI
   (09a-09d) agora cobre os quatro sub-temas do índice de Fase 2 — o que resta de cada um (workflow
   de aprovação/notificação, motores de importação/exportação de arquivo, telas de
   agendamento/efetivação de carga, `ECADMOVSAPC`/convenção `ICAMPO`) está deliberadamente fora
   pelo mesmo motivo de Fiscal Saída, ver "Deliberadamente fora desta leva" na seção do módulo.
   Todos os sub-temas de Integrações/RH/Diversos (10a-10d) já têm leva própria e estão fechados.
5. Específico do módulo Trocas: a emissão fiscal real da NF de devolução (rota não contribuinte,
   `EmissaoFiscalDevolucaoService`) já está implementada — falta (a) um levantamento dedicado de
   `entradaPJ`/`prepara_nf` (`trocas.prg:2384-2703,6048-9911`) antes de portar a rota PJ
   contribuinte, hoje bloqueada com exceção explícita; e (b) revisitar as exceções por
   categoria/marca deliberadamente deixadas de fora desta primeira versão.
6. Específico do módulo Catálogo: a formação de preço de venda (`revetb.prg`) já foi extraída
   para as 5 regras de decisão de `RegraComissaoRevetbService`/`CalculoPrecoVendaRevetbService`/
   `PisoAbsolutoPrecoService`/`ValidacaoLimitesPrecoRevetbService`/`TagAprovacaoPrecoRevetbService`
   — falta validar com o time comercial a semântica de `BPRECO2`/`BPRECO3` e confirmar com o time
   de negócio o achado 🔴 de ausência de alçada humana na aprovação de preço (ver módulo).
7. Específico do módulo Vendas/PDV/Comissões: a comissão cruzada Fast Life já foi extraída para
   configuração explícita (`ComissaoCruzadaFastLifeService`). Restam dois itens maiores, não
   feitos por exigirem modelar tabelas de cadastro não mapeadas (não por decisão de negócio
   pendente): a Política de Remuneração de gerente e a campanha "Produto Ouro" (ver módulo).
   Antes de expandir para PDV/Caixa/TEF (`05a`), validar com o time de negócio o achado 🔴 de
   `LancaFinanceira` (Oracle x DBF invertidos) — é um bug de migração em potencial, não só uma
   decisão de design. Também mapear a rotina externa `recal_comis` (pré-requisito do job batch
   `ger_extrvend`, não localizada na Fase 2) antes de portar `GravaExtrato()`/`EXTRVEND`.
8. Específico do módulo Financeiro: o prazo de validade de pedido de boleto (autocontido) já foi
   extraído (`PrazoValidadePedidoBoletoService`). O resto de boletos bancários (07b) segue
   bloqueado por dois motivos distintos, não um só: o núcleo "sem registro" (`procRetBoleto`)
   depende do módulo PDV/Caixa (`05a`, ainda fora de escopo) para emitir NF/lançar no caixa; o
   modelo "com registro" depende de confirmar com o DBA a estrutura completa de `BOL_REGISTRO`
   (não documentada na Fase 1). Também falta decidir o redesenho de status de boleto
   (`RETBOLBRAD.STATUS='C'` significa sucesso E erro terminal, indistinguíveis sem olhar `OBS`).
9. Específico do módulo Preços/Frete/Parâmetros: a varredura dedicada por pontos de "aprovação
   automática sem gate humano" **já foi feita** (não apenas recomendada) — encontrou mais 3 casos
   do mesmo padrão além dos 3 originais (`revetb.prg`/Catálogo, `edifat.prg`/Financeiro,
   `rtabelaE`/Preços) e 2 achados relacionados de mecanismo distinto; ver decisões de design
   77-81 para a lista completa e a única pendência que restou sem classificar
   (`EINV`/`gan_wms.prg`, módulo Estoque). Antes de usar `CfopService` com dados reais, ainda
   falta popular `SufixoCfop` a partir da tabela `_RNOP`/dados de produção e confirmar com o time
   fiscal a decisão já tomada aqui sobre o bug `[C3]` (ver decisão de design 20) — essa parte
   continua bloqueada por depender de dados de produção, não é algo que a varredura resolvesse.
10. Específico do módulo Integrações/RH/Diversos (10a-10d agora todos com leva própria, incluindo
    devolução ao fornecedor `PDEVCOMP`): confirmar o algoritmo real de `valida_char()` (decisão de
    design 25) e decidir se o evento 16/reabertura automática de ficha (decisão 23) deve ser
    corrigido — ambos os achados foram replicados como no legado, não corrigidos, por serem pontos
    de negócio e não bugs técnicos confirmados. Popular `RegraPiscoent` com os dados reais de
    `PISCOENT` (decisão 26) antes de usar `PisCofinsEntradaService` em produção. Antes de expor
    `importarComoPago` a um fluxo de importação em massa real, decidir sobre a validação de valor
    (decisão 29). Antes de portar os parsers de arquivo de RPS/NFS-e por prefeitura, confirmar as
    decisões 30 e 31 (cancelamento automático sem gate por nota, e a falta de transação entre
    importação e contabilização). Antes de expandir para o restante de 10c/10d, confirmar o papel
    real de "Excelência Operacional" (decisão 32) e decidir sobre a formalização de "divulgação"
    de normativo (decisão 33). Antes de ligar as correções de `FiltroExtracaoService` em produção,
    validar o impacto de volumetria com o time de CRM (decisão 35).
