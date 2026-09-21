# Fase 2 — Regras de Negócio: Módulo Estoque e Movimentação

> Terceiro módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/04-estoque-movimentacao-wms.md](../data-model/04-estoque-movimentacao-wms.md)):
> motor de movimentação física, rastreamento serializado (IMEI/hexa) e WMS, custo médio/reserva/
> inventário, e transferência entre filiais/supply chain.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Movimentação Física de Estoque (EMOVIMTO/ESTOQ) | [03a-movimentacao-fisica-estoque.md](03a-movimentacao-fisica-estoque.md) |
| Rastreamento Serializado (IMEI/Hexa) e WMS | [03b-rastreamento-serializado-wms.md](03b-rastreamento-serializado-wms.md) |
| Custo Médio, Reserva e Inventário | [03c-custo-medio-reserva-inventario.md](03c-custo-medio-reserva-inventario.md) |
| Transferência entre Filiais, Supply e Integrações | [03d-transferencia-supply-integracoes.md](03d-transferencia-supply-integracoes.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Função central de estoque com default perigoso
Praticamente toda escrita física de estoque passa por uma única função,
`ATUAL_STOCK()` (`ganlib1.prg:4083-4546`). O tipo de movimento (`MFUNC`, vindo de
`ECADMOV.TFUNC`) **assume "S" (saída) quando vem vazio** — ou seja, uma falha silenciosa de
configuração de tipo de movimento pode debitar estoque por engano em vez de simplesmente falhar.
Numa reescrita, esse tipo de default implícito deveria virar erro explícito. Ver
[03a](03a-movimentacao-fisica-estoque.md).

### 🔴 Função crítica sem definição em lugar nenhum do código-fonte
`SelEstoq()` é chamada em pelo menos 17 pontos (incluindo `trocas.prg` e `despack.prg`) mas
**não existe em nenhum arquivo `.prg` deste checkout**. Ou é uma função de uma biblioteca externa
não incluída na cópia do código-fonte disponível, ou o arquivo que a define está faltando.
Precisa ser localizada antes de qualquer tentativa de replicar a lógica de baixa de estoque que
depende dela. Ver [03a](03a-movimentacao-fisica-estoque.md).

### 🔴 Validação dupla de IMEI desativada na oficialização do romaneio
Dentro de `Wms_oficializa_romaneio()`, a chamada a `validaImeiOfRom_Wms()` está **comentada no
código atual**. A única validação de IMEI realmente ativa hoje ocorre durante a separação física
via mensageria RI13/RI14 — não há segunda checagem no momento em que o romaneio é fechado. Ver
[03b](03b-rastreamento-serializado-wms.md).

### 🟡 Momento exato da baixa de estoque na venda, finalmente identificado
`caixa_lib.prg` (fechamento de cupom/carrinho no PDV) **nunca chama `ATUAL_STOCK`** — o estoque
só é debitado quando a NF é efetivamente emitida (`Gera_PKNota_Cx` → `GeraNf`/`Gera_Nfe`), não no
fechamento do carrinho. Isso é um detalhe de timing importante para quem for desenhar o fluxo de
checkout no sistema novo. Ver [03a](03a-movimentacao-fisica-estoque.md).

### 🟡 Cálculo de custo médio automático não encontrado no escopo investigado
`cor_media.prg`/`cor_media2016.prg` estão **desabilitadas** (mesmo achado já confirmado no
módulo Fiscal Saída, achado 🟡 — duas equipes diferentes bateram na mesma rotina morta). A única
ferramenta ativa de custo médio (`rot_medmovel.prg`) só sobrescreve valores via importação manual
de CSV — não recalcula automaticamente. O agente não localizou, dentro do escopo lido, o ponto
onde o custo médio é recalculado automaticamente ao entrar mercadoria — ficou como lacuna a
investigar antes de dar como resolvido. Ver [03c](03c-custo-medio-reserva-inventario.md).

### 🟡 Nomenclatura enganosa (mais 3 casos, somam-se aos da Fase 1)
- `calc_ultvm.prg` não calcula custo médio — só atualiza a data da última venda.
- `inventerc.prg` não é inventário físico geral — é inventário de mercadoria de terceiros/
  consignação (`ETERC`) em filiais fechadas.
- `caixa_lib_old.prg` parece ser cópia morta/backup de `caixa_lib.prg` (código byte-idêntico nos
  trechos de estoque), mas não foi possível confirmar 100% sem o manifesto de build.

Ver [03a](03a-movimentacao-fisica-estoque.md) e [03c](03c-custo-medio-reserva-inventario.md).

### 🟡 Correção a um dado da própria Fase 1
As tabelas de SLA de transferência são **`TRANSFEXTCD`/`TRANSFINTCD`**, não `TRANSFEXT`/
`TRANSFINT` como registrado no modelo de dados original — e os campos de prazo (`DiasColeta`,
`DiasRecebe`, `DiasUtil`) são strings de dígitos representando dias da semana, não contadores
simples. Vale corrigir a Fase 1 quando houver oportunidade. Ver
[03d](03d-transferencia-supply-integracoes.md).

### 🟢 Confirmações úteis
- A importação EDI de notas do SAP (`gera_nota.prg`) **não grava direto em `ESTOQ`/`EMOVIMTO`**
  — cria apenas registros de staging (`ERENT`+`EREMAT_CP`); o lançamento efetivo em `EMOVIMTO`
  fica para uma etapa de conferência posterior. Isso é uma separação clara entre "receber
  documento" e "afetar estoque" que vale preservar na reescrita.
- Existe uma regra de roteamento logístico via "filiais ponte" (CDs-hub: Pavuna-RJ,
  Contagem-MG, Taquaraí-DF, CD Paraíba) que está em desativação seletiva por rota desde
  2024/2025 — sinal de que o modelo de distribuição está em transição; confirmar o estado alvo
  antes de portar essa lógica.

## O que isso significa para uma reescrita em Java

1. **Nunca replicar o default silencioso de `MFUNC='S'`** — todo movimento de estoque deve ter
   tipo explícito; ausência de tipo deve ser erro, não suposição de saída.
2. **Localizar e entender `SelEstoq()` antes de portar qualquer rotina que dependa dela** —
   é um bloqueador de entendimento, não só de código.
3. Modelar a baixa de estoque como parte do fluxo de **emissão fiscal**, não do fechamento de
   carrinho/cupom — mantém a mesma semântica de negócio observada no legado.
4. Não portar `cor_media.prg`/`cor_media2016.prg`/código morto relacionado — investigar
   primeiro onde (se em algum lugar) o custo médio realmente é recalculado hoje.
5. Decidir conscientemente a nova política de disponibilidade/reserva de estoque, aproveitando
   as ~10 regras de expiração de reserva já mapeadas em `res_tecn.prg` (Fase 2) em vez de
   replicá-las cegamente uma a uma.

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg`
(60-90 mil linhas cada), grep de declarações de função por palavras-chave do sub-tema seguido de
leitura apenas do corpo das funções candidatas. Toda regra cita a fonte; toda dedução sem
confirmação explícita está marcada **[INFERÊNCIA]**. Cada documento termina com uma lista de
pontos que precisam de validação humana antes de qualquer reescrita.
