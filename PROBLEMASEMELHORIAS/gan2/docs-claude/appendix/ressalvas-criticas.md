# Ressalvas Críticas — Ler Antes de Usar o Modelo de Dados

> Este arquivo consolida armadilhas e correções encontradas pelos 12 agentes que documentaram
> o modelo de dados, especificamente porque **nomes de tabela no GAN nem sempre indicam o que
> a tabela realmente guarda**. Qualquer reescrita do sistema deve ler isto primeiro.

## Tabelas cujo nome engana

| Tabela | Nome sugere | É de fato | Onde está documentada |
|---|---|---|---|
| `JCOMP`, `JCADOC`, `JCADOCP` | Nomenclatura financeira genérica | **Pedido de Compra** a fornecedor (cabeçalho/itens) — não é contas a pagar nem boleto | [data-model/08](../data-model/08-financeiro-boletos-pagar-ocorrencias.md) |
| `BLBOLETIM`, `BLBOLETIMS` | Boleto bancário | **Boletim de Avaliação de Desempenho** de vendedores (nota por indicador/mês) | [data-model/08](../data-model/08-financeiro-boletos-pagar-ocorrencias.md) |
| `TCTP` | Títulos a receber (junto com TCREC/TCPG_VEN) | Títulos **a pagar** — fornecedores/transportadoras de frete | [data-model/07](../data-model/07-financeiro-receber-carne.md) |
| `TLOJMOV`, `TLOJ_L`, `TLOJSDO`, `TLOJLANC`, `EMOVCEL`, `ATLOJMOV` | Movimentação de **estoque** de loja | Movimentação **financeira de caixa** (fechamento de caixa, saldos, lançamentos) | [data-model/04](../data-model/04-estoque-movimentacao-wms.md) |
| `QLOC` | — | Alias legado de 4 caracteres para a tabela Oracle real **`ESTOQLOC`** | [data-model/10](../data-model/10-precos-frete-parametros.md) |
| `CARQNORMA` | Tabela | **Não é tabela** — é uma variável macro (`cArqNorma` em `gan_rgp.prg`) que resolve para `CNORMA` ou `BNORMA` conforme o contexto | [data-model/11](../data-model/11-integracoes-externas-rh-diversos.md) |
| `ARQ_CP` | Tabela | **Não é tabela** — variável em `gan_467.prg` que macro-resolve para `FCARP_CP` ou `FCPED_CP` conforme condição de negócio | [data-model/01](../data-model/01-fiscal-saida.md) |
| `AFRSAID` | Tabela distinta | **Não é tabela distinta** — é um segundo alias/cursor aberto sobre a própria `FRSAID`, para acesso paralelo | [data-model/01](../data-model/01-fiscal-saida.md) |
| `ARQSAP` | Uma tabela fixa | Alias **genérico reaproveitado** por rotinas diferentes (`ver_media.prg`, `monitor_sap_v2.prg`) com estruturas completamente distintas entre si | [data-model/01](../data-model/01-fiscal-saida.md) |
| `EXTRACAO` | Uma tabela fixa | Alias **temporário reaproveitado** por 5 rotinas não relacionadas (`SS_GAN_EXT_*`, `rel_consiste_zfungan.prg`), cada uma com seu próprio `DbCreate` — as estruturas não coexistem | [data-model/11](../data-model/11-integracoes-externas-rh-diversos.md) |
| `VVTMP2` | Tabela | Confirmada **temporária** — criada em runtime via `TOTAL ON...TO` dentro de `gan_89.prg`, herda estrutura de `VMBASE`, nunca persistida | [data-model/12](../data-model/12-lista-casamento-e-residuais.md) |
| `FR_NFE_TMP` | Tabela persistente | **Temporária** — espelho local de `FR_NFE` criado via `DbCreate`, não persiste no Oracle | [data-model/01](../data-model/01-fiscal-saida.md) |
| `AGE_DET` | Tabela de frete/entrega | **Temporária** — reconstruída a partir de FRSERV/notas/RPS em `gi_rel_os.prg`/`lib_serv.prg`; tangencial ao domínio "frete", incluída ali por classificação de conveniência | [data-model/10](../data-model/10-precos-frete-parametros.md) |

## Classificação de domínio incorreta na fase de agrupamento (deste processo)

Estas tabelas foram atribuídas a um domínio pela IA que fez o agrupamento inicial (eu, na
orquestração), mas os agentes especializados identificaram que pertencem melhor a outro
domínio de negócio. O conteúdo é correto, apenas a "pasta" pode não ser a mais intuitiva:

- `CABENT` — documentada em [01-fiscal-saida.md](../data-model/01-fiscal-saida.md), mas conceitualmente pertence ao domínio de **entrada/EDI de compras** (CNPJ fornecedor, CFOP, recebimento de mercadoria).

## Conflitos entre fontes que precisam de validação humana/DBA antes de reescrever

1. **`ERENT`** — precisão de campos monetários diverge entre duas análises legadas já validadas
   em produção (ambas citadas em `_consolidado_analises_legadas.md`); mantidas as duas versões
   lado a lado em [02-fiscal-entrada-edi-compras.md](../data-model/02-fiscal-entrada-edi-compras.md),
   sem resolver arbitrariamente.
2. **`ECADMOV.TC_EST`** — uma análise legada diz que `0` = movimento afeta estoque; a análise de
   correção de um bug de produção mais recente implica o oposto. Ver
   [06-cadastros-cliente-fornecedor-geografia.md](../data-model/06-cadastros-cliente-fornecedor-geografia.md).
   **Não usar este campo numa reescrita sem confirmar o comportamento real no Oracle de produção.**
3. **`FTROCAS_CP` vs. `FTROCAS_IT`** — uma análise legada antiga menciona uma tabela `FTROCAS_IT`
   (prefixo `N`) para itens de troca; nenhum alias `ftrocas_it` existe no código-fonte atual.
   Provavelmente nomenclatura de uma versão anterior do sistema — a tabela real e atual é
   `FTROCAS_CP` (prefixo `C`). Ver [03-trocas-devolucoes-garantias.md](../data-model/03-trocas-devolucoes-garantias.md).
4. **`FSAPCTB.REFERENCIA`** — string posicional codificada (`"NE"/"NS"` + filial + doc + série)
   que é a ponte crítica fiscal↔contábil com o SAP. Validar formato exato com o time contábil
   antes de qualquer reescrita. Ver [02-fiscal-entrada-edi-compras.md](../data-model/02-fiscal-entrada-edi-compras.md).
5. **`SPARAMTO`** — vários contadores de numeração de documento têm comentários no código
   (`//APOLL0 - SPARAMTO - MODIFICADO`) sugerindo migração em andamento para um mecanismo
   centralizado de sequência (`ConsultaId()`). Uma reescrita deveria considerar já nascer com
   o mecanismo novo, não replicar os contadores por filial. Ver [10-precos-frete-parametros.md](../data-model/10-precos-frete-parametros.md).

## Regra de negócio incerta preservada textualmente

- **`SUPDIGCORT`** (Fast Shop — cortesia em trocas): comentário original do autor expressa incerteza
  sobre a regra "cortesia perdida após a 2ª troca". Preservado verbatim no documento — validar com
  a área de negócio antes de reimplementar. Ver [03-trocas-devolucoes-garantias.md](../data-model/03-trocas-devolucoes-garantias.md).

## Bugs de produção já documentados nas análises legadas (não corrigidos aqui, apenas herdados)

- **`EXTPESQ`** (pesquisas de satisfação) tem 4 bugs confirmados nas análises legadas consolidadas:
  canal "U" nunca é selecionável; lógica do filtro "pesquisas anteriores" está invertida; campo
  `FVF` é ignorado nos tipos E/F; `DTENTREGA` é gravado num registro residual errado. Uma
  reescrita deve decidir conscientemente se replica o comportamento (compatibilidade) ou corrige.
  Ver [11-integracoes-externas-rh-diversos.md](../data-model/11-integracoes-externas-rh-diversos.md).

## Nota sobre segurança

`gan.ini` (e variantes `gan.ini_qa`, `gan.ini_dev` etc.) contêm **usuário e senha em texto puro**
das conexões Oracle (`CONNSTRING`, `CONNSTRING1`–`CONNSTRING4`). Esta documentação
deliberadamente **não reproduz** essas credenciais. Qualquer reescrita deve mover essas
credenciais para um cofre de segredos (vault/variáveis de ambiente gerenciadas), nunca para
arquivo texto versionado.
