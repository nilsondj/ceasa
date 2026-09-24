package br.com.fastshop.gan.normativos.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Um slot de aprovador técnico — equivalente ao trio {@code CATn}/{@code CAPn}/{@code CDTn} do
 * legado (`gan_rgp.prg`, ver correção de nomenclatura na Fase 2, seção 8.3: {@code CAT*} é o
 * <b>nome</b> do aprovador, não uma data, e {@code CAP*} é o <b>flag de voto</b>, não o nome).
 *
 * <p><b>Correção estrutural deliberada (achado "Bug C" da Fase 2)</b>: o legado tem 7 campos
 * discretos (`CAT1..CAT7`) e a rotina de reabertura para nova edição (`rg_11`) só zera os slots
 * 1-5, deixando 6 e 7 com dados do ciclo anterior. Aqui os slots vivem numa lista
 * ({@link NormaInterna#getAprovadores()}) — reabrir para edição limpa a lista inteira
 * ({@code List#clear()}), tornando esse reset parcial estruturalmente impossível de reproduzir.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class SlotAprovador {

    @Column(length = 60)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VotoAprovador voto = VotoAprovador.PENDENTE;

    private LocalDate dataVoto;

    public SlotAprovador(String nome) {
        this.nome = nome;
        this.voto = VotoAprovador.PENDENTE;
    }
}
