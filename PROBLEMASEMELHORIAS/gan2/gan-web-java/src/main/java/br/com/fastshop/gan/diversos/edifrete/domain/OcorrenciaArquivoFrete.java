package br.com.fastshop.gan.diversos.edifrete.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code CTRLARQD} — detalhamento de uma ocorrência dentro de um arquivo EDI-Frete,
 * relacionada 1:N a {@link ArquivoIntegracaoFrete} por {@code CHAVE}. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 7.1.
 *
 * <p><b>Correção estrutural deliberada</b>: o legado grava {@code DETALHE} como uma string
 * posicional (CD nas posições 44-45, número da NF nas posições 51-56, série nas posições 65-66),
 * decodificada por substring toda vez que é lida (`gan_5d.prg:55219,55225-55227`) — uma fonte
 * clássica de bug de posicionamento silencioso se o layout mudar. Esta reescrita grava os campos
 * decodificados diretamente ({@link #getCdFilial()}, {@link #getNumeroNf()}, {@link #getSerie()}),
 * eliminando a decodificação por posição em tempo de leitura.
 */
@Entity
@Table(name = "ocorrencia_arquivo_frete")
@Getter
@Setter
@NoArgsConstructor
public class OcorrenciaArquivoFrete {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chave_arquivo", nullable = false)
    private ArquivoIntegracaoFrete arquivo;

    /** {@code CODEVENTO}. */
    @Column(name = "codigo_evento", nullable = false, length = 10)
    private String codigoEvento;

    @Column(name = "cd_filial", length = 2)
    private String cdFilial;

    @Column(name = "numero_nf", length = 10)
    private String numeroNf;

    @Column(name = "serie", length = 3)
    private String serie;
}
