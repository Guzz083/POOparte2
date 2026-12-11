package br.edu.unifacisa.atendimento.model;

import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** RN05 (situação da consulta) e RN06 (registro do atendimento). Não usa banco. */
class ConsultaTest {

    private Medico medico;
    private Medico outroMedico;
    private Consulta consulta;

    @BeforeEach
    void preparar() {
        Paciente paciente = new Paciente(1, "Paciente Teste", "paciente@teste.com", "123456", null, null);
        medico = new Medico(2, "Médico Teste", "medico@teste.com", "123456", "CRM-1", "Clínica");
        outroMedico = new Medico(3, "Outro Médico", "outro@teste.com", "123456", "CRM-2", "Cardiologia");
        consulta = new Consulta(paciente, medico, LocalDateTime.of(2030, 1, 10, 9, 0));
    }

    @Test
    @DisplayName("RN02: consulta nova começa agendada")
    void consultaNovaComecaAgendada() {
        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
    }

    // ---------------------------------------------------------------- RN05

    @Test
    @DisplayName("RN05: consulta agendada pode ser cancelada")
    void cancelarConsultaAgendada() {
        consulta.cancelar();
        assertEquals(StatusConsulta.CANCELADA, consulta.getStatus());
    }

    @Test
    @DisplayName("RN05: consulta cancelada não pode ser cancelada de novo")
    void naoCancelaConsultaCancelada() {
        consulta.cancelar();
        RegraNegocioException erro = assertThrows(RegraNegocioException.class, consulta::cancelar);
        assertEquals("Esta consulta já está cancelada e não pode mais ser alterada.", erro.getMessage());
    }

    @Test
    @DisplayName("RN05: consulta realizada não pode ser cancelada")
    void naoCancelaConsultaRealizada() {
        consulta.registrarAtendimento(medico, "Paciente bem.");
        assertThrows(RegraNegocioException.class, consulta::cancelar);
        assertEquals(StatusConsulta.REALIZADA, consulta.getStatus());
    }

    @Test
    @DisplayName("RN05: consulta cancelada não recebe registro de atendimento")
    void naoRegistraAtendimentoEmConsultaCancelada() {
        consulta.cancelar();
        assertThrows(RegraNegocioException.class,
                () -> consulta.registrarAtendimento(medico, "Observação"));
        assertEquals(StatusConsulta.CANCELADA, consulta.getStatus());
    }

    // ---------------------------------------------------------------- RN06

    @Test
    @DisplayName("RN06: o médico da consulta registra o atendimento")
    void medicoDaConsultaRegistraAtendimento() {
        consulta.registrarAtendimento(medico, "  Pressão normal. Retorno em 6 meses.  ");
        assertEquals(StatusConsulta.REALIZADA, consulta.getStatus());
        assertEquals("Pressão normal. Retorno em 6 meses.", consulta.getObservacoes());
    }

    @Test
    @DisplayName("RN06: outro médico não pode registrar o atendimento")
    void outroMedicoNaoRegistra() {
        RegraNegocioException erro = assertThrows(RegraNegocioException.class,
                () -> consulta.registrarAtendimento(outroMedico, "Observação"));
        assertEquals("Só o médico da consulta pode registrar o atendimento.", erro.getMessage());
        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
    }

    @Test
    @DisplayName("RN06: observações em branco são recusadas")
    void observacoesSaoObrigatorias() {
        assertThrows(RegraNegocioException.class, () -> consulta.registrarAtendimento(medico, "   "));
        assertThrows(RegraNegocioException.class, () -> consulta.registrarAtendimento(medico, null));
        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
    }
}
