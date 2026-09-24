package br.com.fastshop.gan.listacasamento.homologacao.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code EFHPROD} (subconjunto relevante ao workflow de aprovação) — Ficha de
 * Homologação de Produto. Ver {@code AprovacaoFichaHomologacaoService} e
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 1.
 *
 * <p><b>Correção deliberada em relação ao legado (achado 🔴 da Fase 2, §1.2)</b>: o acesso à
 * aprovação Comercial no legado tem um bypass hardcoded por login (`"MARIE_"`) e o menu de
 * aprovação em geral libera um conjunto fixo de logins individuais
 * (`"MARIE_JULIO_MILTONS_TAKASHI_"`), apesar de um comentário do próprio código (`SR9226138`)
 * documentar uma limpeza de hardcodes que ficou incompleta. Esta reescrita usa exclusivamente
 * autorização por papel/grupo (resolvida por quem chama, mesmo padrão já usado em
 * `AprovacaoNormaService`/`AprovacaoTrocaService`) — nunca lista de nomes literais.
 */
@Entity
@Table(name = "ficha_homologacao")
@Getter
@Setter
@NoArgsConstructor
public class FichaHomologacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    @Column(name = "ncm", length = 10)
    private String ncm;

    /** {@code HLINHA} — usada na restrição de acesso à aprovação Comercial por linha de produto. */
    @Column(name = "linha", length = 4)
    private String linha;

    @Column(name = "usuario_aprovacao_comercial", length = 40)
    private String usuarioAprovacaoComercial;
    @Column(name = "data_aprovacao_comercial")
    private LocalDate dataAprovacaoComercial;

    @Column(name = "usuario_aprovacao_cadastro", length = 40)
    private String usuarioAprovacaoCadastro;
    @Column(name = "data_aprovacao_cadastro")
    private LocalDate dataAprovacaoCadastro;

    @Column(name = "usuario_aprovacao_financeira", length = 40)
    private String usuarioAprovacaoFinanceira;
    @Column(name = "data_aprovacao_financeira")
    private LocalDate dataAprovacaoFinanceira;

    @Column(name = "usuario_aprovacao_contabil", length = 40)
    private String usuarioAprovacaoContabil;
    @Column(name = "data_aprovacao_contabil")
    private LocalDate dataAprovacaoContabil;

    /** {@code lMpdoBem} — retorno de {@code mp_bem_contabil()}, resolvido por quem chama. */
    @Column(name = "elegivel_mp_do_bem", nullable = false)
    private boolean elegivelMpDoBem;

    /** {@code HAP_ISENTO} — resposta a "Produto tera incentivo da MP do Bem?", só relevante junto com a aprovação contábil. */
    @Column(name = "incentivo_mp_do_bem")
    private Boolean incentivoMpDoBem;

    public boolean temAprovacao(TipoAprovacaoFicha tipo) {
        return switch (tipo) {
            case COMERCIAL -> usuarioAprovacaoComercial != null;
            case CADASTRO -> usuarioAprovacaoCadastro != null;
            case FINANCEIRA -> usuarioAprovacaoFinanceira != null;
            case CONTABIL -> usuarioAprovacaoContabil != null;
        };
    }

    /**
     * Gate de vendibilidade — equivalente à condição de `ganlib6.prg:5377` que decide se o
     * registro em MAT/ECADMAT é criado/atualizado.
     */
    public boolean prontaParaEfetivacao() {
        boolean basicas = temAprovacao(TipoAprovacaoFicha.COMERCIAL) && temAprovacao(TipoAprovacaoFicha.FINANCEIRA)
                && temAprovacao(TipoAprovacaoFicha.CADASTRO);
        if (!basicas) {
            return false;
        }
        return !elegivelMpDoBem || temAprovacao(TipoAprovacaoFicha.CONTABIL);
    }
}
