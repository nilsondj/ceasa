package br.com.fastshop.gan.rh.ponto.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.rh.ponto.domain.ConfiguracaoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.domain.StatusConsistenciaPonto;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Valida {@code TAC_PontoOK}, incluindo a replicação literal (não corrigida) do teste
 * par/ímpar de marcações — ver Javadoc de {@link ConsistenciaPontoService}.
 */
class ConsistenciaPontoServiceTest {

    private static final LocalDate DATA = LocalDate.of(2026, 9, 24);
    private final ConsistenciaPontoService service = new ConsistenciaPontoService();

    private ConfiguracaoTac parametros(int maxHorasDiaMinutos, int maxHoraExtraDiaMinutos) {
        ConfiguracaoTac cfg = new ConfiguracaoTac("PADRAO");
        cfg.setMaxHorasDiaMinutos(maxHorasDiaMinutos);
        cfg.setMaxHoraExtraDiaMinutos(maxHoraExtraDiaMinutos);
        cfg.setIntervaloAutoliberacaoSegundos(1800);
        return cfg;
    }

    private Marcacao marcacao(int minutos) {
        return new Marcacao("123", DATA, minutos, "E");
    }

    @Test
    void semParametrosNaoValidaNada() {
        var resultado = service.verificar(List.of(marcacao(480)), null, List.of(), 500);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.OK);
    }

    @Test
    void duasMarcacoesContagemParBloqueiaPorReplicacaoLiteralDoCodigoLegado() {
        // 2 marcações (entrada+saída) = contagem PAR -> bloqueia, replicando mod(len,2)=0 do
        // legado tal como está no código, não a intenção descrita no comentário/mensagem.
        var resultado = service.verificar(List.of(marcacao(480), marcacao(1020)), parametros(600, 120), List.of(), 1020);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.BLOQUEADO);
        assertThat(resultado.mensagem()).contains("Marcacao de entrada/retorno nao localizada");
    }

    @Test
    void umaMarcacaoContagemImparNaoBloqueiaPorEsseMotivo() {
        // 1 marcação = ímpar -> passa da checagem par/ímpar; jornada corrida até "agora".
        var resultado = service.verificar(List.of(marcacao(480)), parametros(600, 120), List.of(), 500);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.OK);
    }

    @Test
    void tresMarcacoesComAlmocoInsuficienteBloqueia() {
        ConfiguracaoTac cfg = parametros(600, 120);
        cfg.setAlmocoObrigatorio(true);
        cfg.setMinAlmocoMinutos(60);

        // intervalo entre 2a e 3a marcação = 10 min < 60 min minimo
        var resultado = service.verificar(
                List.of(marcacao(480), marcacao(720), marcacao(730)), cfg, List.of(), 730);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.BLOQUEADO);
        assertThat(resultado.mensagem()).contains("almoco");
    }

    @Test
    void jornadaDentroDoLimiteFicaOk() {
        // 3 marcações (ímpar, não cai na checagem par/ímpar): par completo 480-960 (8h) + trecho
        // corrido de 970 até "agora" (10 min) = 490 min, dentro do limite de 600 min (10h)
        var resultado = service.verificar(
                List.of(marcacao(480), marcacao(960), marcacao(970)), parametros(600, 120), List.of(), 980);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.OK);
    }

    @Test
    void excessoDentroDaJanelaDeToleranciaRequerAutoliberacao() {
        ConfiguracaoTac cfg = parametros(480, 120); // limite 8h, max HE 2h
        cfg.setIntervaloAutoliberacaoSegundos(1800); // 30 min

        // 1 marcação as 08:00 (480), agora as 08:20 depois do turno completo (par bloquearia, use
        // impar: 1 marcação so, jornada corrida = agora - 480)
        var resultado = service.verificar(List.of(marcacao(480)), cfg, List.of(), 480 + 480 + 20);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.REQUER_AUTOLIBERACAO);
        assertThat(resultado.minutosExcedente()).isEqualTo(20);
    }

    @Test
    void excessoAlemDoLimiteDeHoraExtraBloqueiaSemAutoliberacao() {
        ConfiguracaoTac cfg = parametros(480, 60); // limite 8h, max HE 1h

        var resultado = service.verificar(List.of(marcacao(480)), cfg, List.of(), 480 + 480 + 90);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.BLOQUEADO);
    }

    @Test
    void excessoForaDaJanelaSemLiberacaoHexBloqueiaPedindoGerente() {
        ConfiguracaoTac cfg = parametros(480, 120);
        cfg.setIntervaloAutoliberacaoSegundos(600); // 10 min

        var resultado = service.verificar(List.of(marcacao(480)), cfg, List.of(), 480 + 480 + 20);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.BLOQUEADO);
        assertThat(resultado.mensagem()).contains("gerente");
    }

    @Test
    void liberacaoHexVigenteCobrindoHorarioLiberaMesmoComExcesso() {
        ConfiguracaoTac cfg = parametros(480, 120);
        cfg.setIntervaloAutoliberacaoSegundos(600);
        int agora = 480 + 480 + 20;

        LiberacaoTac hex = new LiberacaoTac();
        hex.setTipo(TipoLiberacaoTac.HEX);
        hex.setDataInicio(DATA);
        hex.setHoraInicioMinutos(agora - 5);
        hex.setHoraFimMinutos(agora + 60);
        hex.setDataConfig(LocalDateTime.now());
        hex.setUsuarioConfig("teste");

        var resultado = service.verificar(List.of(marcacao(480)), cfg, List.of(hex), agora);

        assertThat(resultado.status()).isEqualTo(StatusConsistenciaPonto.OK);
    }
}
