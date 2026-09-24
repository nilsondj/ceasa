# GAN — Visão Geral do Sistema

> Documentação gerada por engenharia reversa do código-fonte em
> `C:\Users\119447631\fontesgan\PROBLEMASEMELHORIAS\gan2`. Objetivo: detalhe suficiente
> para que outra IA/engenheiro reescreva o sistema sem acesso ao código original.
> Onde a informação não pôde ser confirmada no código, está marcada **[INFERÊNCIA]**.

## 1. O que é o GAN

**GAN** é o ERP interno da **Fast Shop S.A.** (confirmado em `gan.ini`, chave `RAZAOSOCIAL = FAST SHOP S.A.`),
uma rede varejista brasileira de eletrodomésticos e eletroeletrônicos. O sistema cobre o ciclo
completo de operação de uma rede de lojas + e-commerce + distribuição:

- Fiscal (emissão/cancelamento de NF-e de entrada e saída, NFS-e, inutilização, contingência)
- Estoque e movimentação entre filiais/CD, WMS
- Vendas em loja (PDV/caixa), TEF (pagamento com cartão), cupom fiscal/ECF/SAT
- Comércio eletrônico: integração com site próprio, VTEX, marketplaces
- Financeiro: contas a receber (carnê/carteira própria), boletos, contas a pagar, conciliação
- Comissionamento e metas de vendedores
- CRM, garantias estendidas (seguradoras: Zurich, Assurant, RSA, Mapfre), assistência técnica
- **Lista de Casamento** (bridal registry) — serviço tradicional da Fast Shop
- Integrações corporativas: SAP (contábil), M1 (operadoras de celular), Correios, TMS/transportadoras,
  EDI com fornecedores, WCS/e-commerce, Serasa (crédito), sistemas de bitsys/cartão

## 2. Stack Tecnológica

| Camada | Tecnologia |
|---|---|
| Linguagem | **xHarbour / Harbour** (dialeto Clipper/xBase), arquivos `.prg` |
| Compilador/Build | `hbmake` via arquivos `.bc`; wrapper `hbm.sh`; scripts `compall.sh` / `compila_N.sh` / `compileall.sh` compilam toda a base em lote, saída em log (`a.log`) |
| Runtime compilado | Executáveis `.xhb` (um por programa/rotina de entrada) |
| Plataforma de produção | **IBM AIX 64-bit** (`CC=gcc -maix64`, `harbour.cfg`) |
| Banco de dados | **Oracle** (Instant Client 11.2), acesso via **SQLRDD** (`REQUEST SQLRDD, SR_ORACLE` em `xgan.ch`) — um RDD (Replaceable Database Driver) do Harbour que expõe tabelas Oracle como work areas Clipper (`ALIAS->CAMPO`, `DbUseArea`, `DbSeek`, `DbSetOrder`), sem exigir SQL explícito para operações básicas de CRUD |
| SQL direto | Quando necessário, consultas via `TCQuery`/comandos SQL embutidos nos `.prg` para relatórios e integrações |
| Múltiplas bases Oracle | `gan.ini` define várias `CONNSTRING*` distintas (schemas: `fastpaf`/GANSUPPRD, `leigan`, `fastservice`, `wisganprd`) — o sistema conecta simultaneamente a mais de um schema/banco Oracle conforme o módulo |
| Mensageria | **IBM MQ** (MQ File Transfer / `mqft`) usado nas integrações Karaf (ver seção 5) |
| Terminal/Interface | Aplicação texto (TUI) via `TBrowse`, `Achoice`, telas de terminal AIX (não é interface gráfica) |
| Controle de versão | **CVS** (pastas `CVS/` espalhadas pelo projeto e subpastas) |
| E-mail/notificação | Rotinas `cpmail*`, `e_netmail.prg`, `elearning_netmail.prg` |
| Web/APIs | Programas `api-*.prg` expõem endpoints HTTP (provavelmente via CGI — ver `cgigan.cgi`/`cgigan.prg`) consumidos por sistemas externos (site, apps, integradores) |

## 3. Estrutura de Diretórios

O repositório está **majoritariamente em um único diretório flat** (`gan2/`), sem separação por
módulo — a organização é apenas por convenção de nome de arquivo (prefixos como `api-`, `cor_`
[correção], `ger_`/`gera_` [geração], `ext*`/`extrai*` [extração], `bi_` [BI/exportação],
`m1_` [operadora M1], `edi*` [EDI], `rh*`, etc.). Subpastas relevantes:

| Pasta | Conteúdo |
|---|---|
| `/` (raiz) | ~1.436 arquivos `.prg` (fonte), ~1.218 `.gc` (config de compilação `hbmake`, um por `.prg` compilável), `.ch` (headers/includes compartilhados), `.sh` (scripts de build e execução batch/cron), `.ini*` (configuração por ambiente) |
| `tefapi/` | Biblioteca em **C** (`tef_api.c`, `libtcp.c`, `tef.h`) para integração com terminais de **TEF** (pagamento com cartão) — compilada separadamente (`tef.bc`, `libtef.a.xbp`) |
| `Karaf_NDDigital/` | Configuração **Apache Karaf** (OSGi) para integração via MQ File Transfer com **NDDigital** (provável parceiro logístico/fiscal), com pastas `Producao/` e `QA/` contendo Blueprint XML (`jaas_module_bp-1.0.xml`, `mqft_nddigital_bp-1.0.xml`) |
| `Karaf_Neogrid/` | Configuração Apache Karaf equivalente para integração com **Neogrid** (rede de EDI/colaboração com fornecedores/varejo), com um "concentrador" e um "integrador" MQFT distintos |
| `docs-claude/` | **Esta documentação** (gerada nesta sessão) |
| `docs/` | Documentação gerada por outra ferramenta de IA (IBM Bob) rodando em paralelo — não tocar/depender dela |

## 4. Arquivos de Configuração por Ambiente

O sistema roda em pelo menos 4 ambientes distintos, cada um com seu `gan.ini*`:

- `gan.ini` — produção (aponta para `TNS=GANSUPPRD`, razão social Fast Shop)
- `gan.ini_qa` — homologação/QA
- `gan.ini_dev` — desenvolvimento
- `gan.ini_mario`, `gan.ini_sercon`, `gan.ini_ganev`, `gan.ini_exportbi` — variações para desenvolvedor/processo específico (ex.: exportação de BI)
- `gan_security.ini.{dev,qa,prod}` — parâmetros de segurança por ambiente

O `gan.ini` define, entre outras chaves: caminhos de trabalho no filesystem AIX (`CPATH*`),
strings de conexão Oracle (`CONNSTRING`, `CONNSTRING1..4` — **contêm usuário/senha em texto
puro no arquivo; tratar como segredo, não reproduzir em documentação pública**), URLs de
integração com o site Fast Shop (`CURLTRACKINGFAST`, `CURLLOGINFAST`), flags de feature
(`ATIVARECF`, `CREGUAORACLE`, `CBASETREINA`) e diretórios de troca de arquivo com o
e-commerce/WCS (`CPATHWCS`, `CPATHESTOQUEWCS`, `CPATHPRECOWCS`, `CPATHCLIENTEWCS`).

## 5. Arquitetura de Integração (visão macro)

```
                         ┌─────────────────────────┐
                         │   GAN (xHarbour/AIX)     │
                         │  ~1400 rotinas .prg      │
                         │  SQLRDD → Oracle         │
                         └────────────┬─────────────┘
                                      │
      ┌───────────────┬──────────────┼───────────────┬─────────────────┐
      │                │              │               │                 │
 api-*.prg        tefapi (C)     Karaf_NDDigital   Karaf_Neogrid    Site/WCS/VTEX
 (endpoints HTTP  integração     (MQ File Transfer  (MQ File        (arquivos em
  via cgigan.cgi) terminal TEF   com NDDigital)     Transfer com    /home2/site,
                                                     Neogrid/EDI     /home2/wcs)
                                                     fornecedores)
      │
 Sistemas externos: M1 (operadoras celular), SAP (contábil), Correios,
 TMS/transportadoras, Serasa (crédito), seguradoras (Zurich/Assurant/RSA/Mapfre),
 bitsys/adquirentes de cartão, SEFAZ (NF-e/NFS-e)
```

Principais mecanismos de integração observados no código:
1. **Arquivos em disco** trocados via diretórios `CPATH*` do `gan.ini` (import/export batch, ex. `CPATHESTOQUE`, `CPATHPRECO`, `CPATHFRETES`) — processados por rotinas em lote (cron).
2. **APIs HTTP** (`api-*.prg`), aparentemente expostas via CGI (`cgigan.cgi` → `cgigan.prg` → `cgigan_classe.prg`/`cgigan_metodo.prg`), para chamadas síncronas (billing, order, inventory, pricing, seller, customer, address, TMS, e-mail, SMS, assinatura digital, autenticação).
3. **Filas** (`api-*-filas.prg`) — padrão de processamento assíncrono via fila própria (tabela de controle), não necessariamente MQ.
4. **IBM MQ / MQ File Transfer** via Apache Karaf — para integrações corporativas maiores (NDDigital, Neogrid), rodando como serviço OSGi separado do runtime xHarbour.
5. **XML** — emissão/leitura de NF-e/NFS-e/CT-e (`importa_xml_nfe.prg`, `importa_xml_cte.prg`, `gera_xml_cte.prg`, `gera_xml_repr.prg`).

## 6. Convenções de Código (ver também `AGENTS.md`)

- Funções: `PascalCase` (ex.: `CancelaNFePorChave()`)
- Variáveis locais: Notação húngara + camelCase (`cChaveNFe`, `nContador`, `lRetorno`, `aArray`)
- Campos de tabela: MAIÚSCULAS, acessados como `ALIAS->CAMPO`
- Funções estáticas: `STATIC FUNCTION`
- Alerta customizado: `MyAlert("linha1^linha2")` no lugar do `Alert()` padrão (separador `^`)
- Padrão de lock obrigatório antes de gravar:
  ```xharbour
  IF !TABELA->(RLock())
     MyAlert("Registro travado por outro usuário")
     RETURN .F.
  ENDIF
  TABELA->CAMPO := valor
  TABELA->(DbUnlock())
  ```
- `KEYDOC_ORI`: chave de documento fiscal formatada como `EMP(1) + FIL(2) + NUMDOC(6) + SERIE(2)` = 11 caracteres, usada para ligar `FR_NFE` ↔ `FRSAID` ↔ `FRSCOMP` (ver `docs-claude/data-model/01-fiscal-saida.md`)
- Índice correto é crítico para performance: ex. `EMOVIMTO` deve usar índice 03 (`MEMP+MFIL+MCOD+DTOS(MDT)`); usar o índice errado causa full table scan (documentado em `AGENTS.md` e nas análises legadas sobre `EST_DIA`)
- Cada rotina batch tem uma variante `*dbg` (`.gc` de debug) e uma de produção — mesmo fonte `.prg`, configs de build (`.gc`) diferentes

## 7. Execução em Produção (batch/cron)

Padrão observado em todos os `.sh` de execução:
```bash
export ORACLE_HOME=/opt/oracle/instantclient_11_2
export TNS_ADMIN=/opt/oracle/instantclient_11_2
export LD_LIBRARY_PATH=/opt/oracle/instantclient_11_2:/usr/local/lib/xharbour:/usr/local/lib
export TERMINFO=/usr/local/share/terminfo
export TERM=vt430

StartTime=$(date +"%T")
logcron.xhb programa I PROCESSO $StartTime >> $LOG 2>&1   # marca início na tabela de log de cron
programa.xhb >> $LOG 2>&1                                  # executa a rotina
logcron.xhb programa F PROCESSO $StartTime >> $LOG 2>&1   # marca fim
```
Isso indica um **scheduler de cron do AIX** disparando dezenas/centenas de `.xhb` de forma
recorrente, cada um registrando início/fim numa tabela de controle (provável `LOGCRON`, ver
apêndice de inventário — não estava no top de uso e não foi priorizado no modelo de dados
detalhado desta fase).

## 8. Escopo desta Documentação (progresso por fase)

Dado o tamanho do sistema (~1.436 arquivos-fonte, dezenas de módulos de negócio, centenas de
tabelas Oracle referenciadas), o trabalho foi dividido em fases:

**Fase 1 — Modelo de Dados (completa, todos os 12 domínios):**
- **194 tabelas** (work areas com uso ≥150 ocorrências no código, o núcleo operacional real do
  sistema) documentadas em detalhe em `docs-claude/data-model/*.md`, organizadas por domínio de
  negócio, totalizando ~13.000 linhas de documentação.
- **[Leia primeiro: Ressalvas Críticas](appendix/ressalvas-criticas.md)** — lista consolidada de
  tabelas cujo nome engana (ex. `TLOJMOV` não é estoque, é caixa financeiro), aliases que não são
  tabelas reais, e conflitos entre fontes que exigem validação humana antes de qualquer reescrita.
- Um **inventário completo** de ~1.600 work areas distintas referenciadas no código está em
  `docs-claude/appendix/inventario_completo_work_areas.txt` (nome + frequência de uso), para
  priorizar fases futuras.
- Os ~46 documentos de análise técnica pré-existentes (validados em produção) foram consolidados
  em `docs-claude/appendix/_consolidado_analises_legadas.md` e usados como fonte primária onde
  disponíveis.

**Fase 2 — Regras de Negócio (completa, 12 de 12 domínios, ~30.000 linhas):** ver índice completo
na seção 9 abaixo. Cobre todos os domínios de dados mapeados na Fase 1: Cadastros, Fiscal Saída,
Estoque, Trocas/Devoluções, Vendas/PDV/Comissões, Catálogo de Produtos, Financeiro, Preços/Frete/
Parâmetros, Fiscal Entrada/EDI, Integrações Externas/RH/Diversos, e Lista de Casamento.

**Fase 3 — Reescrita em Java (9 módulos: Cadastros, Estoque, Trocas e Devoluções, Catálogo de
Produtos, Vendas/PDV/Comissões, Financeiro, Preços/Frete/Parâmetros, Integrações Externas/RH/
Diversos, Lista de Casamento):** ver `gan-web-java/README.md`. Spring Boot com as regras de negócio da Fase 2
efetivamente implementadas e testadas (não só entidades vazias) — prova de conceito do pipeline
documentação→código, generalizando de um piloto único para múltiplos domínios de negócio.

- Camada de aplicação (APIs/telas/jobs completos, além do que já foi capturado como regra de
  negócio) e requisitos não-funcionais (segurança operacional, infraestrutura, observabilidade)
  ainda não têm uma fase dedicada.

## 9. Índice das Regras de Negócio (Fase 2)

| # | Módulo | Arquivo |
|---|---|---|
| 1 | Cadastros (Cliente/Fornecedor/Login/CEP/Integrações) | [business-rules/00-cadastros-indice.md](business-rules/00-cadastros-indice.md) |
| 2 | Fiscal Saída (Emissão/Impostos/SEFAZ/NFS-e) | [business-rules/02-fiscal-saida-indice.md](business-rules/02-fiscal-saida-indice.md) |
| 3 | Estoque e Movimentação | [business-rules/03-estoque-indice.md](business-rules/03-estoque-indice.md) |
| 4 | Trocas e Devoluções | [business-rules/04-trocas-indice.md](business-rules/04-trocas-indice.md) |
| 5 | Vendas, PDV e Comissões | [business-rules/05-vendas-pdv-indice.md](business-rules/05-vendas-pdv-indice.md) |
| 6 | Catálogo de Produtos | [business-rules/06-catalogo-indice.md](business-rules/06-catalogo-indice.md) |
| 7 | Financeiro | [business-rules/07-financeiro-indice.md](business-rules/07-financeiro-indice.md) |
| 8 | Preços, Frete e Parâmetros | [business-rules/08-precos-frete-parametros-indice.md](business-rules/08-precos-frete-parametros-indice.md) |
| 9 | Fiscal Entrada e EDI de Compras | [business-rules/09-fiscal-entrada-edi-indice.md](business-rules/09-fiscal-entrada-edi-indice.md) |
| 10 | Integrações Externas, RH e Diversos | [business-rules/10-integracoes-rh-diversos-indice.md](business-rules/10-integracoes-rh-diversos-indice.md) |
| 11 | Lista de Casamento | [business-rules/11-lista-casamento-indice.md](business-rules/11-lista-casamento-indice.md) |

## 10. Índice do Modelo de Dados

| # | Domínio | Arquivo |
|---|---|---|
| 1 | Fiscal — Notas Fiscais de Saída (NF-e) | [data-model/01-fiscal-saida.md](data-model/01-fiscal-saida.md) |
| 2 | Fiscal — Notas Fiscais de Entrada e EDI de Compras | [data-model/02-fiscal-entrada-edi-compras.md](data-model/02-fiscal-entrada-edi-compras.md) |
| 3 | Trocas, Devoluções e Garantias | [data-model/03-trocas-devolucoes-garantias.md](data-model/03-trocas-devolucoes-garantias.md) |
| 4 | Estoque, Movimentação e WMS | [data-model/04-estoque-movimentacao-wms.md](data-model/04-estoque-movimentacao-wms.md) |
| 5 | Catálogo de Produtos e Cadastros Técnicos | [data-model/05-catalogo-produtos-cadastros-tecnicos.md](data-model/05-catalogo-produtos-cadastros-tecnicos.md) |
| 6 | Cadastros de Cliente, Fornecedor e Geografia | [data-model/06-cadastros-cliente-fornecedor-geografia.md](data-model/06-cadastros-cliente-fornecedor-geografia.md) |
| 7 | Financeiro — Contas a Receber e Carnê | [data-model/07-financeiro-receber-carne.md](data-model/07-financeiro-receber-carne.md) |
| 8 | Financeiro — Boletos, Contas a Pagar e Ocorrências | [data-model/08-financeiro-boletos-pagar-ocorrencias.md](data-model/08-financeiro-boletos-pagar-ocorrencias.md) |
| 9 | Vendas, Comissões, Metas, PDV e TEF | [data-model/09-vendas-comissoes-metas-pdv-tef.md](data-model/09-vendas-comissoes-metas-pdv-tef.md) |
| 10 | Tabelas de Preço, Frete e Parâmetros | [data-model/10-precos-frete-parametros.md](data-model/10-precos-frete-parametros.md) |
| 11 | Integrações Externas, RH e Diversos | [data-model/11-integracoes-externas-rh-diversos.md](data-model/11-integracoes-externas-rh-diversos.md) |
| 12 | Lista de Casamento e Tabelas Residuais | [data-model/12-lista-casamento-e-residuais.md](data-model/12-lista-casamento-e-residuais.md) |

## 11. Glossário Rápido

| Termo | Significado |
|---|---|
| EMP / FIL | Empresa / Filial |
| NF / NF-e | Nota Fiscal (Eletrônica) |
| NFS-e | Nota Fiscal de Serviço Eletrônica |
| CT-e | Conhecimento de Transporte Eletrônico |
| SEFAZ | Secretaria da Fazenda (autoridade fiscal estadual) |
| ICMS / IPI / PIS / COFINS | Tributos brasileiros sobre venda/circulação de mercadorias |
| TEF | Transferência Eletrônica de Fundos (pagamento com cartão no PDV) |
| ECF / SAT | Emissor de Cupom Fiscal / Sistema de Autenticação e Transmissão (equipamentos fiscais de PDV) |
| CD | Centro de Distribuição |
| WMS | Warehouse Management System |
| ORM | Ordem de Coleta (logística reversa/trocas) |
| GI | Garantia de Instalação |
| M1 | Integração com operadora de telefonia móvel |
| Lista de Casamento | Serviço de lista de presentes de casamento (bridal registry), marca registrada da Fast Shop |
| SQLRDD | Driver Harbour que mapeia tabelas Oracle como work areas Clipper |
| Regua | Sistema de regras/parâmetros de negócio configuráveis (`Regua()`, `ganregua`) |
