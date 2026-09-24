package br.com.fastshop.gan.normativos.domain;

/**
 * Circular Normativa (CN) ou Boletim Normativo (BN) — no legado, {@code CARQNORMA} é uma
 * variável macro (`"cnorma"`/`"bnorma"`) que faz o mesmo código operar sobre duas tabelas
 * fisicamente idênticas (`CNORMA`/`BNORMA`). Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 8.1.
 *
 * <p><b>Correção estrutural deliberada</b>: em vez de replicar as duas tabelas físicas idênticas,
 * esta reescrita unifica {@code CNORMA}/{@code BNORMA} numa única tabela com este discriminador —
 * evita duplicação de schema/lógica e, como efeito colateral, torna o achado 🟡 "Bug B" (mensagem
 * de reprovação sempre citando "Circular Normativa", mesmo para Boletim) impossível de reintroduzir
 * por acidente, já que {@link #getDescricao()} é a única fonte do texto usado em mensagens.
 */
public enum TipoNorma {
    CIRCULAR("Circular Normativa"),
    BOLETIM("Boletim Normativo");

    private final String descricao;

    TipoNorma(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }
}
