package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida a tag de auditoria automática BAPROV (revetb.prg:191-195,704-709,735-738,759-763). */
class TagAprovacaoPrecoRevetbServiceTest {

    private final TagAprovacaoPrecoRevetbService service = new TagAprovacaoPrecoRevetbService();

    @Test
    void precoPromocionalRecalculadoGeraTagOkCfM() {
        assertThat(service.determinarTag(true, true, false, false)).isEqualTo("ok_cf.M");
    }

    @Test
    void margemLiquidaBateComPisoGeraTagGan() {
        assertThat(service.determinarTag(true, false, true, false)).isEqualTo("gan");
    }

    @Test
    void filialOuTabela75Ou76ComBaprovVazioGeraTagOk() {
        assertThat(service.determinarTag(true, false, false, true)).isEqualTo("ok");
    }

    @Test
    void baprovVazioSemNenhumaCondicaoEspecialGeraTagAutomatico() {
        assertThat(service.determinarTag(true, false, false, false)).isEqualTo("AUTOMATICO");
    }

    @Test
    void baprovJaPreenchidoSemCondicaoEspecialNaoSobrescreve() {
        assertThat(service.determinarTag(false, false, false, false)).isNull();
        assertThat(service.determinarTag(false, false, false, true)).isNull();
    }
}
