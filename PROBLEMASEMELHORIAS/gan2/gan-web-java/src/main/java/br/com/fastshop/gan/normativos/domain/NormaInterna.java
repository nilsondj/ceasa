package br.com.fastshop.gan.normativos.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code CNORMA}/{@code BNORMA} no legado — Circular ou Boletim
 * Normativo interno. Ver {@code AprovacaoNormaService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 8.
 *
 * <p><b>Simplificação deliberada desta primeira versão</b>: não modela {@code CDIVULGA} (campo
 * memo de texto livre de "controle de divulgação", já documentado na Fase 2 como um processo
 * manual sem estrutura nem gate de sistema) nem {@code CNS_EXC}/{@code CNS_HIST} (exceções por
 * norma e histórico de versões anteriores) — ver README.
 */
@Entity
@Table(name = "norma_interna")
@Getter
@Setter
@NoArgsConstructor
public class NormaInterna {

    /** Máximo de aprovadores técnicos suportados — equivalente a {@code CAT1..CAT7}. */
    public static final int MAXIMO_APROVADORES = 7;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoNorma tipo;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(length = 2000)
    private String objetivo;

    @Column(length = 4000)
    private String texto;

    @Column(nullable = false, length = 60)
    private String autor;

    @Column(nullable = false)
    private int versao = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EstagioNorma estagio = EstagioNorma.ELABORADA;

    /** CNORMA.CVIG. */
    @Column(name = "data_vigencia")
    private LocalDate dataVigencia;

    /** CNORMA.CDIV. */
    @Column(name = "data_divulgacao")
    private LocalDate dataDivulgacao;

    /**
     * {@code fetch = EAGER} deliberado (diverge do padrão LAZY de {@code @ElementCollection}):
     * todo endpoint de {@code NormaInternaController} devolve {@code aprovadores} via
     * {@code NormaResponse}, e a entidade normalmente chega desanexada no ponto em que a resposta
     * é montada (busca/`save` correm em transações próprias, curtas, que já fecharam —
     * `open-in-view=false`). Com LAZY, isso lançava {@code LazyInitializationException} em
     * praticamente toda chamada real do controller — bug real encontrado por auditoria dedicada.
     * A coleção é pequena por natureza (no máximo {@link #MAXIMO_APROVADORES}), então EAGER aqui
     * não é o mesmo risco de N+1 que seria numa coleção grande.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "norma_interna_aprovador", joinColumns = @JoinColumn(name = "norma_id"))
    @OrderColumn(name = "posicao")
    private List<SlotAprovador> aprovadores = new ArrayList<>();

    @Version
    private Long versaoOtimista;
}
