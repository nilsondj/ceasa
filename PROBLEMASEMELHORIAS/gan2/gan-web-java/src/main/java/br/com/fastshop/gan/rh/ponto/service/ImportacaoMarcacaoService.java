package br.com.fastshop.gan.rh.ponto.service;

import br.com.fastshop.gan.rh.ponto.domain.LinhaMarcacaoImportada;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Processa uma linha já extraída do arquivo de marcações do terminal TAC — equivalente ao núcleo
 * de negócio de {@code TAC_ImportarPonto} (`ganlib3.prg:54300-54520`). O parsing do layout
 * posicional do arquivo {@code pt*.txt} não é portado (ver README); esta classe assume que a
 * linha já chegou estruturada. Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.3.
 */
@Service
public class ImportacaoMarcacaoService {

    private final MarcacaoRepository repository;

    public ImportacaoMarcacaoService(MarcacaoRepository repository) {
        this.repository = repository;
    }

    /**
     * @param intervaloDescarteSegundos {@code int_min_pt} de {@code RHCFGTAC} — distância mínima,
     *                                   em segundos, entre duas marcações do mesmo crachá/dia para
     *                                   que ambas sejam consideradas válidas; abaixo disso, a nova
     *                                   marcação é gravada com {@code descartada = true}, mas
     *                                   sempre gravada (nunca rejeitada)
     */
    public void processar(LinhaMarcacaoImportada linha, int intervaloDescarteSegundos) {
        switch (linha.operacao()) {
            case "D" -> processarExclusao(linha);
            case "I", "U" -> processarInsercaoOuAtualizacao(linha, intervaloDescarteSegundos);
            default -> throw new IllegalArgumentException("Operacao invalida: " + linha.operacao());
        }
    }

    private void processarExclusao(LinhaMarcacaoImportada linha) {
        repository.findByCrachaAndDataAndHoraAndTipo(linha.cracha(), linha.data(), linha.hora(), linha.tipo())
                .ifPresent(repository::delete);
    }

    private void processarInsercaoOuAtualizacao(LinhaMarcacaoImportada linha, int intervaloDescarteSegundos) {
        Optional<Marcacao> existente = repository.findByCrachaAndDataAndHoraAndTipo(
                linha.cracha(), linha.data(), linha.hora(), linha.tipo());
        if (existente.isPresent()) {
            return;
        }
        Marcacao marcacao = new Marcacao(linha.cracha(), linha.data(), linha.hora(), linha.tipo());
        marcacao.setDescartada(existeMarcacaoProxima(linha, intervaloDescarteSegundos));
        repository.save(marcacao);
    }

    private boolean existeMarcacaoProxima(LinhaMarcacaoImportada linha, int intervaloDescarteSegundos) {
        List<Marcacao> doDia = repository.findByCrachaAndData(linha.cracha(), linha.data());
        int limiteMinutos = Math.max(1, intervaloDescarteSegundos / 60);
        return doDia.stream().anyMatch(m -> Math.abs(m.getHora() - linha.hora()) < limiteMinutos);
    }
}
