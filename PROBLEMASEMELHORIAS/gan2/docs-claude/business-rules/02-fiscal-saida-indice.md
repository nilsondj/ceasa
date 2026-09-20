# Fase 2 — Regras de Negócio: Módulo Fiscal Saída (NF-e/NFC-e/NFS-e)

> Segundo módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/01-fiscal-saida.md](../data-model/01-fiscal-saida.md)): emissão de nota fiscal de
> venda, cálculo de impostos, comunicação com a SEFAZ, cancelamento/inutilização, e NFS-e/RPS.
> Este é o módulo de **maior risco de compliance fiscal** documentado até agora — quase todo
> documento termina com uma seção explícita de pontos que exigem validação humana/contábil antes
> de qualquer linha de código ser escrita.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Emissão de NF-e/NFC-e de Venda | [02a-emissao-nfe-venda.md](02a-emissao-nfe-venda.md) |
| Cálculo de Impostos (ICMS/ICMS-ST/DIFAL/PIS/COFINS) | [02b-calculo-impostos-nfe.md](02b-calculo-impostos-nfe.md) |
| SEFAZ, Cancelamento e Monitoramento | [02c-sefaz-cancelamento-monitoramento.md](02c-sefaz-cancelamento-monitoramento.md) |
| NFS-e, RPS e Notas Complementares | [02d-nfse-rps-complementares.md](02d-nfse-rps-complementares.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 O conflito de merge não resolvido volta a aparecer — agora como bloqueador fiscal
`IsContribuinte` (`ganlib4.prg:72469-72473`, já flagrado em
[Cadastros](00-cadastros-indice.md#-marcador-de-conflito-de-merge-não-resolvido-em-produção))
foi encontrado **de forma independente por um terceiro agente**, desta vez porque essa função
controla silenciosamente se ICMS-ST e DIFAL se aplicam a uma venda. Três achados independentes
(cadastro, integração SAP, cálculo de imposto) convergindo no mesmo ponto do código é o sinal
mais forte que temos de que isso precisa ser resolvido com o time fiscal **antes** de qualquer
outra coisa nesse módulo.

### 🔴 Arredondamento fiscal inconsistente (bug real, não hipotético)
`MyRound` **trunca** em vez de arredondar; `Round`/`Round_Tx` se comportam diferente; os três são
usados de forma misturada, às vezes dentro da mesma função de cálculo de imposto. Há uma citação
de rejeição real pela SEFAZ associada a isso. Ver [02b](02b-calculo-impostos-nfe.md).

### 🔴 Dessincronização real entre status local e SEFAZ (ticket de produção)
Existe um job corretivo (`revisor_nfe.prg`, referência de chamado `RITM0044085`) criado
especificamente porque `FRSAID.SCANC` pode dessincronizar do cancelamento real na SEFAZ. Isso é
um sintoma de arquitetura, não um bug pontual — a reescrita deveria corrigir a causa raiz (ex.:
NF como fonte de verdade vs. evento assíncrono), não replicar o job de correção.
Ver [02c](02c-sefaz-cancelamento-monitoramento.md).

### 🟡 `gera_nota.prg` não é o que o nome sugere
Apesar do nome, não é o motor de emissão de venda — é um utilitário batch de importação de notas
de entrada/transferência do SAP. O fluxo real de emissão está espalhado entre `caixa_lib.prg` e
funções dentro de `ganlib1.prg`/`ganlib2.prg`/`ganlib3.prg`. Isso é o tipo de armadilha de
nomenclatura que só aparece lendo o código de verdade — grep de campos (Fase 1) não pega isso.
Ver [02a](02a-emissao-nfe-venda.md).

### 🟡 Numeração de NF: dois motores coexistindo + um caso real de colisão
Sequence Oracle vs. contador DBF com lock, mais um caso documentado de colisão de numeração
entre as filiais 63 e CD Cajamar. Ver [02a](02a-emissao-nfe-venda.md).

### 🟡 `Gera_Nfe` duplicada de forma divergente em 4 arquivos diferentes
Não há uma única implementação canônica da geração do XML de NFe — o comportamento pode divergir
sutilmente dependendo de qual cópia é chamada. Ver [02c](02c-sefaz-cancelamento-monitoramento.md).

### 🟡 Duas fórmulas de DIFAL/Partilha não-equivalentes
A fórmula de produção (`ganlib6.prg`) e a usada em `duas_calc_icmspro.prg` (ferramenta de
correção em lote) não produzem o mesmo resultado — não usar a segunda como referência canônica.
Ver [02b](02b-calculo-impostos-nfe.md).

### 🟡 NFS-e: fallback silencioso de alíquota de ISS e regra distinta para o Rio de Janeiro
Pelo menos 4 caminhos divergentes de resolução de alíquota de ISS, com fallback silencioso para
5% quando nada é encontrado (sem alertar o operador); Rio de Janeiro tem uma regra de prazo de
cancelamento hardcoded de 30 dias, diferente do resto do sistema. Ver [02d](02d-nfse-rps-complementares.md).

### 🟢 Confirmação arquitetural: GAN não fala com a SEFAZ diretamente
O sistema monta o XML e enfileira para **Neogrid**/**NDDigital** via Apache Karaf/MQ — explica as
pastas `Karaf_NDDigital/` e `Karaf_Neogrid/` já vistas na Fase 1. `ler_retornonfe.prg` está
desativado com comentário do autor confirmando essa migração de arquitetura.

## O que isso significa para uma reescrita em Java

1. **Não iniciar a reescrita fiscal sem antes resolver `IsContribuinte`** com o time de negócio/fiscal — é o ponto de maior risco combinado (aparece em 3 módulos diferentes).
2. Definir **uma única** estratégia de arredondamento monetário (ex.: `BigDecimal` com `RoundingMode` explícito e documentado por tipo de imposto) — não portar `MyRound`/`Round`/`Round_Tx` como estão.
3. Tratar cancelamento como **máquina de estados com reconciliação assíncrona explícita** (idealmente orientada a evento/callback do provedor Neogrid/NDDigital), em vez de um campo `SCANC` que pode dessincronizar.
4. Consolidar as 4 cópias de `Gera_Nfe` numa única implementação antes de traduzir para Java.
5. Tratar alíquota de ISS como **configuração explícita por município**, nunca com fallback silencioso — se faltar configuração, deve falhar de forma visível, não assumir 5%.

## Metodologia (igual à do módulo Cadastros)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg`
(60-90 mil linhas cada), grep de declarações de função por palavras-chave do sub-tema seguido de
leitura apenas do corpo das funções candidatas. Toda regra cita a fonte; toda dedução sem
confirmação explícita está marcada **[INFERÊNCIA]**. Dado o risco fiscal, cada documento termina
com uma lista priorizada (🔴/🟡/🟢) de pontos que precisam de validação humana/contábil.
