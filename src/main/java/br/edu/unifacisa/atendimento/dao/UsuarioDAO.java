package br.edu.unifacisa.atendimento.dao;

import br.edu.unifacisa.atendimento.db.ConexaoBD;
import br.edu.unifacisa.atendimento.exception.PersistenciaException;
import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;
import br.edu.unifacisa.atendimento.model.Perfil;
import br.edu.unifacisa.atendimento.model.Secretaria;
import br.edu.unifacisa.atendimento.model.Usuario;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Acesso à tabela usuarios (RF05).
 * Todo SQL usa PreparedStatement com "?" (RNF01) e todos os recursos JDBC
 * são fechados com try-with-resources (RNF02).
 */
public class UsuarioDAO implements Dao<Usuario> {

    /** Custo do BCrypt pedido na RN07. */
    private static final int CUSTO_BCRYPT = 10;

    /** Reconhece um texto que já é um hash BCrypt ($2a$, $2b$ ou $2y$ + 56 caracteres). */
    private static final Pattern HASH_BCRYPT = Pattern.compile("^\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}$");

    private static final String COLUNAS =
            "id, nome, email, senha, perfil, crm, especialidade, cpf, telefone, criado_em";

    private static final String SQL_INSERIR =
            "INSERT INTO usuarios (nome, email, senha, perfil, crm, especialidade, cpf, telefone) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private static final String SQL_ATUALIZAR =
            "UPDATE usuarios SET nome = ?, email = ?, senha = ?, perfil = ?, crm = ?, "
            + "especialidade = ?, cpf = ?, telefone = ? WHERE id = ?";

    private static final String SQL_EXCLUIR = "DELETE FROM usuarios WHERE id = ?";

    private static final String SQL_BUSCAR_POR_ID =
            "SELECT " + COLUNAS + " FROM usuarios WHERE id = ?";

    private static final String SQL_BUSCAR_POR_EMAIL =
            "SELECT " + COLUNAS + " FROM usuarios WHERE email = ?";

    private static final String SQL_LISTAR_TODOS =
            "SELECT " + COLUNAS + " FROM usuarios ORDER BY id";

    private static final String SQL_LISTAR_POR_PERFIL =
            "SELECT " + COLUNAS + " FROM usuarios WHERE perfil = ? ORDER BY nome";

    // ------------------------------------------------------------------ CRUD

    @Override
    public Usuario inserir(Usuario usuario) {
        // RN07: a senha vira hash BCrypt antes do INSERT
        String hash = prepararSenha(usuario.getSenha());

        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_INSERIR, Statement.RETURN_GENERATED_KEYS)) {
            preencherCampos(ps, usuario, hash);
            ps.executeUpdate();

            try (ResultSet chaves = ps.getGeneratedKeys()) {
                if (chaves.next()) {
                    usuario.setId(chaves.getInt(1));
                }
            }
            usuario.setSenha(hash); // o objeto passa a guardar o hash, nunca a senha pura
            return usuario;
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new RegraNegocioException(mensagemDuplicado(e));
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível cadastrar o usuário.", e);
        }
    }

    @Override
    public void atualizar(Usuario usuario) {
        // RN07: na troca de senha, a nova senha também vira hash.
        // Se a senha não mudou, o objeto já guarda o hash e ele é mantido.
        String hash = prepararSenha(usuario.getSenha());

        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_ATUALIZAR)) {
            preencherCampos(ps, usuario, hash);
            ps.setInt(9, usuario.getId());
            if (ps.executeUpdate() == 0) {
                throw new RegraNegocioException("Usuário não encontrado: id " + usuario.getId() + ".");
            }
            usuario.setSenha(hash);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new RegraNegocioException(mensagemDuplicado(e));
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível atualizar o usuário.", e);
        }
    }

    @Override
    public void excluir(int id) {
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_EXCLUIR)) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0) {
                throw new RegraNegocioException("Usuário não encontrado: id " + id + ".");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            // A chave estrangeira de consultas impede apagar quem tem consultas
            throw new RegraNegocioException(
                    "Não é possível excluir: o usuário tem consultas registradas.");
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível excluir o usuário.", e);
        }
    }

    @Override
    public Optional<Usuario> buscarPorId(int id) {
        List<Usuario> lista = consultar(SQL_BUSCAR_POR_ID, "buscar o usuário", ps -> ps.setInt(1, id));
        return lista.stream().findFirst();
    }

    @Override
    public List<Usuario> listarTodos() {
        return consultar(SQL_LISTAR_TODOS, "listar os usuários", ps -> { });
    }

    // ------------------------------------------------------- buscas extras

    /** Busca pelo e-mail, comparando sempre em minúsculas (RN01). */
    public Optional<Usuario> buscarPorEmail(String email) {
        String normalizado = email == null ? "" : email.trim().toLowerCase();
        List<Usuario> lista = consultar(SQL_BUSCAR_POR_EMAIL, "buscar o usuário",
                ps -> ps.setString(1, normalizado));
        return lista.stream().findFirst();
    }

    /** Lista só os usuários de um perfil (usado no menu para escolher médico ou paciente). */
    public List<Usuario> listarPorPerfil(Perfil perfil) {
        return consultar(SQL_LISTAR_POR_PERFIL, "listar os usuários",
                ps -> ps.setString(1, perfil.getValorBanco()));
    }

    /**
     * Confere e-mail e senha como o login do sistema web faria: compara a senha
     * digitada com o hash gravado, usando BCrypt.checkpw.
     */
    public Optional<Usuario> autenticar(String email, String senhaDigitada) {
        Optional<Usuario> usuario = buscarPorEmail(email);
        if (usuario.isPresent() && senhaDigitada != null
                && BCrypt.checkpw(senhaDigitada, usuario.get().getSenha())) {
            return usuario;
        }
        return Optional.empty();
    }

    // ----------------------------------------------- mapeamento objeto-relacional

    /**
     * Polimorfismo: cria Medico, Secretaria ou Paciente conforme a coluna perfil.
     * Quem chama recebe sempre um Usuario, mas o objeto é da subclasse certa.
     */
    private Usuario montarUsuario(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        String nome = rs.getString("nome");
        String email = rs.getString("email");
        String senha = rs.getString("senha");

        Usuario usuario = switch (Perfil.deValorBanco(rs.getString("perfil"))) {
            case MEDICO -> new Medico(id, nome, email, senha,
                    rs.getString("crm"), rs.getString("especialidade"));
            case SECRETARIA -> new Secretaria(id, nome, email, senha);
            case PACIENTE -> new Paciente(id, nome, email, senha,
                    rs.getString("cpf"), rs.getString("telefone"));
        };

        Timestamp criadoEm = rs.getTimestamp("criado_em");
        if (criadoEm != null) {
            usuario.setCriadoEm(criadoEm.toLocalDateTime());
        }
        return usuario;
    }

    /** Preenche os 8 primeiros "?" de INSERT e UPDATE, conforme a subclasse. */
    private void preencherCampos(PreparedStatement ps, Usuario usuario, String hash) throws SQLException {
        String crm = null, especialidade = null, cpf = null, telefone = null;
        if (usuario instanceof Medico medico) {
            crm = medico.getCrm();
            especialidade = medico.getEspecialidade();
        } else if (usuario instanceof Paciente paciente) {
            cpf = paciente.getCpf();
            telefone = paciente.getTelefone();
        }
        ps.setString(1, usuario.getNome());
        ps.setString(2, usuario.getEmail());
        ps.setString(3, hash);
        ps.setString(4, usuario.getPerfil().getValorBanco());
        ps.setString(5, crm);
        ps.setString(6, especialidade);
        ps.setString(7, cpf);
        ps.setString(8, telefone);
    }

    /** Executa um SELECT e transforma cada linha em objeto. */
    private List<Usuario> consultar(String sql, String acao, Parametros parametros) {
        List<Usuario> usuarios = new ArrayList<>();
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(sql)) {
            parametros.preencher(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    usuarios.add(montarUsuario(rs));
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível " + acao + ".", e);
        }
        return usuarios;
    }

    // ------------------------------------------------------------- auxiliares

    /** Gera o hash BCrypt da senha; se já for um hash (senha não alterada), mantém. */
    static String prepararSenha(String senha) {
        if (senha != null && HASH_BCRYPT.matcher(senha).matches()) {
            return senha;
        }
        return BCrypt.hashpw(senha, BCrypt.gensalt(CUSTO_BCRYPT));
    }

    /** Traduz a violação de UNIQUE para uma mensagem em português. */
    private static String mensagemDuplicado(SQLException e) {
        // A mensagem do MySQL termina com o nome da chave: "... for key 'usuarios.cpf'"
        String texto = String.valueOf(e.getMessage()).toLowerCase();
        int chave = texto.lastIndexOf("key");
        if (chave >= 0 && texto.substring(chave).contains("cpf")) {
            return "Já existe um usuário com este CPF.";
        }
        return "Já existe um usuário com este e-mail.";
    }

    /** Preenche os "?" de um PreparedStatement (usado com lambdas). */
    @FunctionalInterface
    interface Parametros {
        void preencher(PreparedStatement ps) throws SQLException;
    }
}
