# gan-cadastros

Reescrita em **Java (Spring Boot)** de três módulos do sistema GAN (ERP legado em
xHarbour/Harbour da Fast Shop S.A.): **Cadastros**, **Estoque** e **Trocas e Devoluções**.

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
- API REST: cadastro/consulta/bloqueio/desbloqueio de pessoa, busca de CEP, login, troca de senha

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

**Deliberadamente fora desta primeira versão** (ver Javadoc de `RegraElegibilidadeService` e
`OrdemColetaService` para a lista completa):
- Exceções por marca/categoria específica (celular com chip, HP/Compaq, TeleVendas Retira em
  Loja, Click & Collect) e a regra de financiamento BNDES por condição de pagamento — o legado
  tem dezenas de ramos hardcoded para esses casos, não replicados aqui
- Emissão fiscal real da NF de devolução/entrada (`entradaPJ`/`prepara_nf`, ~3.860 linhas de
  cálculo tributário item a item) e a NF "S2" simplificada — dependem do módulo Fiscal Saída,
  ainda não implementado nesta reescrita
- Vínculo de ORM com pedido "Troca por Crédito" (TP) usado como forma de pagamento em nova
  venda — depende do módulo Vendas/PDV
- A incerteza sobre a regra de "cortesia perdida após a 2ª troca" (`SUPDIGCORT`) não é resolvida
  aqui — a Fase 2 já confirmou que a função que a implementaria é código morto no legado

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

## Como rodar

Este ambiente de geração **não tinha Maven instalado**, então o build completo (`mvn`) não pôde
ser executado diretamente aqui. O código foi verificado de duas formas independentes:

1. **Classpath manual**: montado a partir de um repositório Maven local já presente na máquina
   (`~/.m2`), compilado com `javac`/`java` diretamente contra Spring Boot 3.3.4 / Spring Security
   6.3.3 / Hibernate 6 / Jakarta EE reais.
   - **Todas as 148 classes principais** (Cadastros + Estoque + Trocas e Devoluções) compilam
     sem erro — incluindo `JwtService`/`jjwt`, que numa sessão anterior não puderam ser
     compiladas por falta do jar em cache local; desta vez o jar foi localizado e a compilação
     ficou completa.
   - **Os 86 testes unitários passam de verdade** (24 de Cadastros + 17 de Estoque + 45 de
     Trocas e Devoluções) — não só compilam. Rodados via JUnit Platform Launcher (a mesma
     abordagem usada nas sessões anteriores deste projeto, na ausência de `mvn`).
   - Um bug real foi pego por essa verificação e corrigido antes do commit:
     `Set.of(...).contains(null)` lança `NullPointerException` em Java moderno (diferente de um
     `HashSet`), e `RegraElegibilidadeService` chamava isso diretamente com `motivoCodigo`/
     `ocorrenciaCodigo`, que são `null` numa ficha recém-aberta — corrigido com um helper
     `contem(Set, valor)` null-safe.
2. **Confirmação independente**: um `target/surefire-reports/` de uma execução real de `mvn test`
   (feita fora desta sessão, provavelmente pelo usuário num ambiente com Maven) foi encontrado no
   projeto, cobrindo os 24 testes originais de Cadastros — **0 falhas**, batendo exatamente com a
   verificação manual. Isso é boa evidência de que o projeto compila e roda com Maven de verdade,
   não só com o classpath manual desta sessão.

```bash
mvn clean test        # roda os testes (perfil H2 em memória, sem precisar do Oracle)
mvn spring-boot:run   # sobe a API em http://localhost:8080 (Swagger em /swagger-ui.html)
```

Para conectar no Oracle real (schema legado, durante a migração incremental):

```bash
export SPRING_PROFILES_ACTIVE=oracle
export GAN_DB_URL=jdbc:oracle:thin:@//host:porta/servico
export GAN_DB_USER=...
export GAN_DB_PASSWORD=...
export GAN_JWT_SECRET=...   # gerar um segredo real, nunca usar o valor de dev do application.yml
mvn spring-boot:run
```

(A migration `db/migration-oracle/` ainda não existe — precisa ser escrita e validada contra o
schema Oracle real antes desse perfil funcionar; o schema H2 em `db/migration/` é só para
desenvolvimento/CI.)

## Próximos passos sugeridos

1. Resolver as 7 decisões de design listadas acima com o time de negócio.
2. Escrever testes de integração com `ApplicationContext`/`@DataJpaTest` — hoje só há testes
   unitários puros (rápidos, mas não cobrem Flyway/mapeamento JPA real).
3. Considerar renomear o artefato Maven (hoje `gan-cadastros`) para algo mais genérico
   (`gan-web`?), já que o projeto cresceu além do módulo Cadastros — adiado para não causar
   churn desnecessário enquanto o projeto ainda está em fase de prova de conceito.
4. Próximo módulo candidato: ver `docs-claude/business-rules/` (Vendas/PDV/Comissões, Catálogo
   de Produtos, Financeiro, ou Fiscal Saída — este último de maior risco, recomendado por
   último).
5. Específico do módulo Trocas: implementar a emissão fiscal real da NF de devolução/entrada
   quando o módulo Fiscal Saída existir, e revisitar as exceções por categoria/marca
   deliberadamente deixadas de fora desta primeira versão.
