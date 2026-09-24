package br.com.fastshop.gan.listacasamento.homologacao.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code ECADBAR}. Ver {@code ResolucaoEanService}/{@code
 * CadastroRegistroCodigoBarrasService} e
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 4.
 *
 * <p><b>Semântica confirmada com alta confiança pela Fase 2 (três fontes independentes
 * convergentes)</b>: {@link #getCodigoBarraComercial()} (`CODBAR`) é o EAN corrente/oficial do
 * produto no GAN; {@link #getCodigoBarraOriginalFabricante()} (`CBARRA`) é o EAN original tal
 * como recebido do fabricante/fornecedor, preservado para EDI de compra e para a tag fiscal
 * {@code <cBarra>} do SAT/NFC-e; {@link #getCodigoBarraFastShop()} (`CODBARFS`) é o código interno
 * Fast Shop (prefixo fixo {@code "78999999"}), que sobrescreve `CODBAR` quando diverge dele.
 */
@Entity
@Table(name = "registro_codigo_barras")
@Getter
@Setter
@NoArgsConstructor
public class RegistroCodigoBarras {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code CODGAN}. */
    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    /** {@code CODBAR} — EAN comercial/corrente. */
    @Column(name = "codigo_barra_comercial", length = 14)
    private String codigoBarraComercial;

    /** {@code CBARRA} — EAN original do fabricante/fornecedor. */
    @Column(name = "codigo_barra_original_fabricante", length = 14)
    private String codigoBarraOriginalFabricante;

    /** {@code CODBARFS} — código interno Fast Shop, prefixo fixo {@code "78999999"}. */
    @Column(name = "codigo_barra_fast_shop", length = 14)
    private String codigoBarraFastShop;

    /** {@code CTIPO}. */
    @Column(name = "tipo_barra")
    private Integer tipoBarra;

    /** {@code CREETIQ} — produto foi reetiquetado fisicamente com o EAN corrigido. */
    @Column(name = "reetiquetado", nullable = false)
    private boolean reetiquetado;

    /** {@code CVALID} — trava de edição/exclusão: só editável/excluível enquanto não validado. */
    @Column(name = "validado", nullable = false)
    private boolean validado;

    @Column(name = "usuario", length = 40)
    private String usuario;
}
