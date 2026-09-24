package br.com.fastshop.gan.crm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code EDADOSINP} no legado — campanha de marketing vinculada a um
 * certificado de garantia/serviço estendido, gravada por {@code GravaGY()}
 * (`ganlib3.prg:2324-2470`), chamada a partir de {@code caixa_lib.prg} ao vender/cancelar um
 * serviço tipo {@code "Y"} (Suporte Digital/Garantia estendida) no PDV. Ver
 * {@code CampanhaGarantiaService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 4.
 *
 * <p><b>Correção ao data-model (achado da Fase 2, §4.1)</b>: o campo do legado nomeado
 * {@code MNSU} sugere "Número Sequencial Único" de uma transação de pagamento, mas na prática
 * recebe {@code FRSERV->GCERT} — o número do <b>certificado de garantia</b>, não um NSU de
 * cartão/TEF. Esta reescrita já nomeia o campo corretamente como {@link #certificado}.
 */
@Entity
@Table(name = "campanha_garantia")
@Getter
@Setter
@NoArgsConstructor
public class CampanhaGarantia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** EDADOSINP.MNSU — na verdade o certificado de garantia (ver correção de nomenclatura acima). */
    @Column(nullable = false, length = 20)
    private String certificado;

    @Column(name = "codigo_cliente", nullable = false, length = 20)
    private String codigoCliente;

    @Column(name = "tipo_plano", length = 20)
    private String tipoPlano;

    /** EDADOSINP.MINICIO — início de vigência da campanha, base do rateio pro-rata na devolução. */
    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    /** EDADOSINP.MTERMINO — fim de vigência; usado por {@code sCheckVigencia()} para expirar a
     *  campanha automaticamente. */
    @Column(name = "data_termino", nullable = false)
    private LocalDate dataTermino;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusCampanhaGarantia status;

    @Column(length = 60)
    private String marca;

    @Column(length = 60)
    private String modelo;

    @Column(name = "nota_fiscal", length = 10)
    private String notaFiscal;

    /** EDADOSINP.MDTENVIO+MHRENVIO — {@code null} sinaliza "pendente de reenvio" para o job
     *  {@code interpartner.prg}. Toda gravação (inclusão ou mudança de status) zera este campo —
     *  ver {@code CampanhaGarantiaService#registrar}. */
    @Column(name = "data_hora_envio")
    private LocalDateTime dataHoraEnvio;
}
