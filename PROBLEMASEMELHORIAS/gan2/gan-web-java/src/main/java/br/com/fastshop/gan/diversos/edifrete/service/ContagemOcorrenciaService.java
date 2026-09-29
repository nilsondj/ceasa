package br.com.fastshop.gan.diversos.edifrete.service;

import br.com.fastshop.gan.diversos.edifrete.domain.ArquivoIntegracaoFrete;
import br.com.fastshop.gan.diversos.edifrete.domain.OcorrenciaArquivoFrete;
import br.com.fastshop.gan.diversos.edifrete.repository.OcorrenciaArquivoFreteRepository;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conta, para uma lista de NFs, quantos arquivos de ocorrência distintos (`CODARQ="00003"`) foram
 * recebidos referenciando cada uma — equivalente a {@code F_ContaArqOcorrent}
 * (`gan_5d.prg:55160-55260`). Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 7.2.
 *
 * <p>Filiais não habilitadas no parâmetro {@code _CD_EDIFRETE} são ignoradas mesmo com arquivo
 * processado. Códigos de evento não confirmatórios ({@link #CODIGOS_EVENTO_EXCLUIDOS}) não contam.
 * A deduplicação de chaves de arquivo (equivalente ao array auxiliar {@code aBugs} do legado) é
 * estrutural aqui, via {@link Set} — não precisa de um mecanismo de contorno.
 */
@Service
public class ContagemOcorrenciaService {

    private static final String CODIGO_ARQUIVO_OCORRENCIA = "00003";

    /** [INFERÊNCIA] eventos intermediários/informativos, não confirmações válidas de ocorrência. */
    private static final Set<String> CODIGOS_EVENTO_EXCLUIDOS = Set.of(
            "OC501", "OC502", "OC503", "OC504", "OC505", "OC507", "OOK01", "OOK02");

    private final OcorrenciaArquivoFreteRepository repository;

    public ContagemOcorrenciaService(OcorrenciaArquivoFreteRepository repository) {
        this.repository = repository;
    }

    /**
     * {@code @Transactional}: sem isso, {@code repository.findByNumeroNfIn} roda numa transação
     * própria que fecha antes do método retornar (open-in-view=false) — a entidade vem desanexada
     * e o acesso a {@code ocorrencia.getArquivo()} logo abaixo (associação
     * {@code @ManyToOne(fetch = LAZY)}) lança {@code LazyInitializationException} no caminho
     * normal, não só em borda. Bug real encontrado por auditoria dedicada (mesmo padrão já
     * confirmado em {@code ReservaController.liberar}); corrigido mantendo busca e uso do lazy
     * dentro da mesma transação.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> contarPorNf(List<String> numerosNf, Set<String> filiaisHabilitadas) {
        List<OcorrenciaArquivoFrete> ocorrencias = repository.findByNumeroNfIn(numerosNf);
        Map<String, Set<String>> chavesPorNf = new HashMap<>();
        for (String nf : numerosNf) {
            chavesPorNf.put(nf, new HashSet<>());
        }
        for (OcorrenciaArquivoFrete ocorrencia : ocorrencias) {
            if (CODIGOS_EVENTO_EXCLUIDOS.contains(ocorrencia.getCodigoEvento())) {
                continue;
            }
            ArquivoIntegracaoFrete arquivo = ocorrencia.getArquivo();
            if (!CODIGO_ARQUIVO_OCORRENCIA.equals(arquivo.getCodigoArquivo())) {
                continue;
            }
            if (!filiaisHabilitadas.contains(arquivo.getFilial())) {
                continue;
            }
            chavesPorNf.get(ocorrencia.getNumeroNf()).add(arquivo.getChave());
        }
        Map<String, Long> resultado = new HashMap<>();
        chavesPorNf.forEach((nf, chaves) -> resultado.put(nf, (long) chaves.size()));
        return resultado;
    }
}
