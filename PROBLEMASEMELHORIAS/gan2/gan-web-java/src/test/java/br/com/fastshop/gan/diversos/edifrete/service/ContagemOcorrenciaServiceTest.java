package br.com.fastshop.gan.diversos.edifrete.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.diversos.edifrete.domain.ArquivoIntegracaoFrete;
import br.com.fastshop.gan.diversos.edifrete.domain.OcorrenciaArquivoFrete;
import br.com.fastshop.gan.diversos.edifrete.repository.OcorrenciaArquivoFreteRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code F_ContaArqOcorrent}: filtro por CODARQ, filial habilitada, evento excluído e dedup por chave. */
class ContagemOcorrenciaServiceTest {

    private OcorrenciaArquivoFreteRepository repository;
    private ContagemOcorrenciaService service;

    @BeforeEach
    void setUp() {
        repository = mock(OcorrenciaArquivoFreteRepository.class);
        service = new ContagemOcorrenciaService(repository);
    }

    private ArquivoIntegracaoFrete arquivo(String chave, String codigoArquivo, String filial) {
        ArquivoIntegracaoFrete a = new ArquivoIntegracaoFrete();
        a.setChave(chave);
        a.setCodigoArquivo(codigoArquivo);
        a.setFilial(filial);
        return a;
    }

    private OcorrenciaArquivoFrete ocorrencia(ArquivoIntegracaoFrete arquivo, String codigoEvento, String numeroNf) {
        OcorrenciaArquivoFrete o = new OcorrenciaArquivoFrete();
        o.setArquivo(arquivo);
        o.setCodigoEvento(codigoEvento);
        o.setNumeroNf(numeroNf);
        return o;
    }

    @Test
    void contaArquivosDistintosDoTipoOcorrenciaNaFilialHabilitada() {
        ArquivoIntegracaoFrete arquivo1 = arquivo("K1", "00003", "01");
        ArquivoIntegracaoFrete arquivo2 = arquivo("K2", "00003", "01");
        when(repository.findByNumeroNfIn(List.of("123"))).thenReturn(List.of(
                ocorrencia(arquivo1, "OK", "123"),
                ocorrencia(arquivo2, "OK", "123")));

        Map<String, Long> resultado = service.contarPorNf(List.of("123"), Set.of("01"));

        assertThat(resultado.get("123")).isEqualTo(2L);
    }

    @Test
    void ignoraArquivoDeFilialNaoHabilitada() {
        ArquivoIntegracaoFrete arquivo1 = arquivo("K1", "00003", "02");
        when(repository.findByNumeroNfIn(List.of("123"))).thenReturn(List.of(ocorrencia(arquivo1, "OK", "123")));

        Map<String, Long> resultado = service.contarPorNf(List.of("123"), Set.of("01"));

        assertThat(resultado.get("123")).isEqualTo(0L);
    }

    @Test
    void ignoraArquivoDeTipoDiferenteDeOcorrencia() {
        ArquivoIntegracaoFrete arquivoNotfis = arquivo("K1", "00001", "01");
        when(repository.findByNumeroNfIn(List.of("123"))).thenReturn(List.of(ocorrencia(arquivoNotfis, "OK", "123")));

        Map<String, Long> resultado = service.contarPorNf(List.of("123"), Set.of("01"));

        assertThat(resultado.get("123")).isEqualTo(0L);
    }

    @Test
    void ignoraCodigosDeEventoExcluidos() {
        ArquivoIntegracaoFrete arquivo1 = arquivo("K1", "00003", "01");
        when(repository.findByNumeroNfIn(List.of("123"))).thenReturn(List.of(
                ocorrencia(arquivo1, "OC501", "123"),
                ocorrencia(arquivo1, "OOK01", "123")));

        Map<String, Long> resultado = service.contarPorNf(List.of("123"), Set.of("01"));

        assertThat(resultado.get("123")).isEqualTo(0L);
    }

    @Test
    void deduplicaPorChaveDeArquivoMesmoComVariasOcorrenciasNaMesmaNf() {
        ArquivoIntegracaoFrete arquivo1 = arquivo("K1", "00003", "01");
        when(repository.findByNumeroNfIn(List.of("123"))).thenReturn(List.of(
                ocorrencia(arquivo1, "OK1", "123"),
                ocorrencia(arquivo1, "OK2", "123"),
                ocorrencia(arquivo1, "OK3", "123")));

        Map<String, Long> resultado = service.contarPorNf(List.of("123"), Set.of("01"));

        assertThat(resultado.get("123")).isEqualTo(1L);
    }
}
