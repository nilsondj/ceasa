package br.com.fastshop.gan.listacasamento.integracao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida {@code GeraStatusAF()} corrigido: ao contrário do legado, {@code enviado} só vira
 * {@code true} quando o cliente confirma sucesso; falha incrementa tentativas em vez de ser
 * descartada.
 */
class EnvioStatusAfServiceTest {

    private RegistroStatusAfRepository repository;
    private EnvioStatusAfService service;

    @BeforeEach
    void setUp() {
        repository = mock(RegistroStatusAfRepository.class);
        service = new EnvioStatusAfService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private RegistroStatusAf pendente() {
        RegistroStatusAf registro = new RegistroStatusAf();
        registro.setStatus(StatusEventoAf.CONFIRMADA);
        registro.setEnviado(false);
        registro.setTentativasEnvio(0);
        return registro;
    }

    @Test
    void envioComSucessoMarcaEnviadoEDataEnvio() {
        RegistroStatusAf registro = pendente();
        when(repository.findByEnviadoFalseOrderByDataCriacaoAsc()).thenReturn(List.of(registro));
        SiteAfWebServiceClient client = mock(SiteAfWebServiceClient.class);
        when(client.enviar(registro)).thenReturn(true);

        service.drenarFila(client);

        assertThat(registro.isEnviado()).isTrue();
        assertThat(registro.getDataEnvio()).isNotNull();
        assertThat(registro.getTentativasEnvio()).isZero();
    }

    @Test
    void envioComFalhaIncrementaTentativasSemMarcarEnviado() {
        RegistroStatusAf registro = pendente();
        when(repository.findByEnviadoFalseOrderByDataCriacaoAsc()).thenReturn(List.of(registro));
        SiteAfWebServiceClient client = mock(SiteAfWebServiceClient.class);
        when(client.enviar(registro)).thenReturn(false);

        service.drenarFila(client);

        assertThat(registro.isEnviado()).isFalse();
        assertThat(registro.getTentativasEnvio()).isEqualTo(1);
        assertThat(registro.getDataUltimaTentativa()).isNotNull();
    }
}
