package br.com.fastshop.gan.rh.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde ao extrato de pontos de campanha (Match Point/Sony/Clube) de um vendedor em
 * {@code RHVEND}. Ver {@code PontosVendedorService} e
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 2.
 *
 * <p><b>Simplificação deliberada</b>: o legado espalha o saldo "ganho" em 5 campos
 * ({@code HPGANHO}/{@code HPCLUBELG}/{@code HPSONY}/{@code HPGNATAL}/{@code HPPONTOS}) e o
 * "usado" em 4 ({@code HPUSADO}/{@code HPUS_NATAL}/{@code HPUS_VR}/{@code HPBXMANUAL}). A Fase 2
 * confirma que, de código ativo, só {@code HPSONY}/{@code HPCLUBELG} (ganho, só lançamento
 * manual) e {@code HPUSADO} (uso, débito no PDV) têm gravador de fato relevante —
 * {@code HPGANHO}/{@code HPGNATAL}/{@code HPPONTOS} não têm nenhum gravador ativo localizado (o
 * motor de apuração automática {@code mpoint.prg} está morto desde 2007, e seu sucessor
 * {@code campanha_apur.prg} grava numa tabela diferente, {@code FVENDPTS}, não em
 * {@code RHVEND}). Esta reescrita consolida tudo em dois totais, {@link #getTotalGanho()} e
 * {@link #getTotalUsado()}, análogo à consolidação já feita para bloqueio de crédito em
 * {@code CreditoService} (módulo Cadastros).
 */
@Entity
@Table(name = "saldo_pontos_vendedor")
@Getter
@Setter
@NoArgsConstructor
public class SaldoPontosVendedor {

    @Id
    @Column(name = "codigo_vendedor", length = 20)
    private String codigoVendedor;

    @Column(name = "total_ganho", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalGanho = BigDecimal.ZERO;

    @Column(name = "total_usado", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalUsado = BigDecimal.ZERO;

    @Version
    private Long versao;

    public SaldoPontosVendedor(String codigoVendedor) {
        this.codigoVendedor = codigoVendedor;
    }

    public BigDecimal saldoDisponivel() {
        return totalGanho.subtract(totalUsado);
    }
}
