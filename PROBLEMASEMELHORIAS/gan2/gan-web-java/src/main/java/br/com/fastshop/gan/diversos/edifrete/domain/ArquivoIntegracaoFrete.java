package br.com.fastshop.gan.diversos.edifrete.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code CTRLARQM} — controle de arquivos de integração EDI-Frete recebidos de
 * transportadoras. Ver {@code ContagemOcorrenciaService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 7.
 *
 * <p><b>{@code CODARQ="00003"}</b> = arquivo de ocorrências/rastreamento; <b>{@code
 * CODARQ="00001"}</b> = arquivo de notas fiscais (`gan_5d.prg:55163,55288`).
 *
 * <p><b>Simplificação deliberada</b>: {@link #getChave()} (a chave de negócio de 26 posições do
 * legado, usada para deduplicação em `aBugs`) é aqui a chave primária — um `Set`/`@Id` únicos
 * tornam a deduplicação estrutural, sem precisar de um array auxiliar em tempo de leitura.
 */
@Entity
@Table(name = "arquivo_integracao_frete")
@Getter
@Setter
@NoArgsConstructor
public class ArquivoIntegracaoFrete {

    /** {@code CHAVE} — 26 posições: CD/filial, tipo de arquivo, transportadora, romaneio. */
    @Id
    @Column(name = "chave", length = 26)
    private String chave;

    @Column(name = "empresa")
    private Integer empresa;

    @Column(name = "filial", nullable = false, length = 2)
    private String filial;

    @Column(name = "codigo_transportadora", length = 7)
    private String codigoTransportadora;

    /** {@code CODARQ}. */
    @Column(name = "codigo_arquivo", nullable = false, length = 5)
    private String codigoArquivo;

    @Column(name = "data")
    private LocalDate data;

    @Column(name = "hora", length = 8)
    private String hora;

    @Column(name = "nome_arquivo", length = 100)
    private String nomeArquivo;

    @Column(name = "tracking", length = 50)
    private String tracking;

    @Column(name = "reprocessar", nullable = false)
    private boolean reprocessar;

    @Column(name = "usuario", length = 40)
    private String usuario;
}
