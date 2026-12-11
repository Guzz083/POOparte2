# Sistema de Atendimento Médico — módulo Java

Aplicação Java 17+ (Maven) de console que manipula o banco MySQL `atendimento_medico` com objetos:
padrão DAO com CRUD, regras de negócio, exceções próprias, senha em hash BCrypt e testes JUnit 5.
O mesmo banco é usado pela API REST (Node.js + Express) do sistema web.

```
poo-atendimento/
├── banco/schema.sql            cria o banco e as tabelas (contrato com o projeto REST)
├── banco/dados.sql             1 secretária, 2 médicos, 3 pacientes, 4 consultas (senhas em hash)
├── docs/diagrama-classes.png   diagrama de classes UML
├── pom.xml                     MySQL Connector/J, jBCrypt, JUnit 5
└── src/
    ├── main/resources/db.properties.example
    ├── main/java/br/edu/unifacisa/atendimento/
    │   ├── model/      Usuario, Medico, Secretaria, Paciente, Consulta, Perfil, StatusConsulta
    │   ├── db/         ConexaoBD
    │   ├── dao/        Dao<T>, UsuarioDAO, ConsultaDAO
    │   ├── service/    ConsultaService
    │   ├── exception/  RegraNegocioException, PersistenciaException
    │   └── Main.java   menu de console
    └── test/java/br/edu/unifacisa/atendimento/
        ├── model/ConsultaTest.java           RN05 e RN06
        ├── service/ConsultaServiceTest.java  RN03 a RN06
        └── dao/UsuarioDAOTest.java, ConsultaDAOTest.java   DAOs contra o banco
```

## Como executar

1. **Banco:** no MySQL Workbench, execute `banco/schema.sql` e depois `banco/dados.sql`
   (File → Open SQL Script → `Ctrl + Shift + Enter`). Ou no terminal:
   ```
   mysql -u root -p < banco/schema.sql
   mysql -u root -p atendimento_medico < banco/dados.sql
   ```
2. **Configuração:** copie `src/main/resources/db.properties.example` para
   `src/main/resources/db.properties` e preencha `db.senha`. Esse arquivo está no `.gitignore`.
3. **Menu:** rode `Main` na IDE, ou no terminal:
   ```
   mvn compile exec:java -Dexec.mainClass=br.edu.unifacisa.atendimento.Main
   ```
4. **Testes:** `mvn test`, ou na IDE: botão direito em `src/test/java` → Run 'All Tests'.
   Os testes dos DAOs usam o banco (precisam do `db.properties`); cada um cria e apaga os próprios dados.

Usuários do `dados.sql` (senha `123456`): 1 = Carla (secretária), 2 = Dra. Ana e 3 = Dr. Bruno (médicos),
4 = Diego, 5 = Elisa e 6 = Fernanda (pacientes).

## O menu

```
1. Usuários   → cadastrar, listar, buscar por id, buscar por e-mail, editar, excluir, conferir senha (login)
2. Consultas  → agendar, cancelar, registrar atendimento, listar todas, por médico, por paciente e por data
```

Datas são digitadas como `dd/MM/aaaa HH:mm` (ex.: `20/12/2026 14:30`). Toda violação de regra aparece
como `[REGRA] mensagem`, dado inválido como `[DADO INVÁLIDO] mensagem` e falha de banco como
`[ERRO NO BANCO] mensagem`, sem mostrar SQL.

## Onde cada requisito foi atendido

| Ref. | Onde |
|---|---|
| RF05 — CRUD de usuários | `dao/UsuarioDAO` + menu Usuários |
| RF06 — agendar, cancelar, registrar atendimento, listar | `service/ConsultaService` + `dao/ConsultaDAO` + menu Consultas |
| RF07 — listar por médico, paciente e data | `ConsultaDAO.listarPorMedico`, `listarPorPaciente`, `listarPorData` |
| RF08 — menu de console | `Main` |
| RN03 — só data e hora futuras | `ConsultaService.agendar` (relógio injetável para os testes) |
| RN04 — médico sem dois horários iguais | `ConsultaService.agendar` confere antes; o UNIQUE do banco é a segunda barreira (`ConsultaDAO.inserir`) |
| RN05 — realizada e cancelada são finais | `Consulta.cancelar` e `Consulta.registrarAtendimento` |
| RN06 — só o médico da consulta registra; observações obrigatórias | `Consulta.registrarAtendimento` |
| RN07 — senha em hash BCrypt (jBCrypt, custo 10, `$2a$`) | `UsuarioDAO.inserir` e `atualizar` (troca de senha); `dados.sql` já em hash |
| RN08 — exceções próprias em português | `exception/`; tratadas em `Main.executar` |
| RNF01/RNF02 — `PreparedStatement` e try-with-resources | todos os métodos dos DAOs |
| RNF03 — credenciais fora do Git | `.gitignore` + `db.properties.example` |
| RNF04 — `schema.sql` igual ao do projeto REST | `banco/schema.sql` sem alterações |
| RNF05 — testes JUnit 5 | `src/test/java` (30 testes) |

## Design orientado a objetos

| Conceito | Onde |
|---|---|
| Encapsulamento | atributos `private`; setters validam e lançam `IllegalArgumentException` |
| Herança | `Medico`, `Secretaria`, `Paciente` estendem `Usuario`; as exceções estendem `RuntimeException` |
| Abstração | `Usuario` é abstrata; `Dao<T>` é uma interface |
| Polimorfismo | `getPerfil()` e `toString()` sobrescritos; `UsuarioDAO.montarUsuario` devolve a subclasse certa como `Usuario` |
| Associação | `Consulta` guarda objetos `Paciente` e `Medico`, montados com JOIN no `ConsultaDAO` |
| Enumerações | `Perfil` e `StatusConsulta`, convertidos de/para o texto do banco |
| Tratamento de exceções | `RegraNegocioException`, `PersistenciaException` (embrulha a `SQLException`); try-with-resources |
| Generics | `Dao<T>` implementada por `UsuarioDAO` (`Dao<Usuario>`) e `ConsultaDAO` (`Dao<Consulta>`) |

## Decisões tomadas

- As exceções são não verificadas (`RuntimeException`) porque a interface `Dao<T>` não declara `throws`.
- As regras de situação da consulta (RN05 e RN06) ficam na própria `Consulta`; o hash de senha (RN07) fica no `UsuarioDAO`.
- Uma consulta cancelada continua ocupando o horário do médico, porque o `UNIQUE (medico_id, data_hora)` do `schema.sql` (contrato com o projeto REST) conta todas as consultas.
- Excluir um usuário que tem consultas é recusado com mensagem clara, por causa da chave estrangeira.
- Um usuário cadastrado pelo Java entra no sistema web: o hash `$2a$` do jBCrypt é aceito pelo `bcryptjs` da API REST.

## Problemas comuns

- `Access denied for user 'root'` → senha errada no `db.properties`. Depois de corrigir, faça Build → Rebuild Project.
- `Arquivo db.properties não encontrado` → o arquivo precisa estar em `src/main/resources/`.
- `Public Key Retrieval is not allowed` → acrescente `?allowPublicKeyRetrieval=true&useSSL=false` à `db.url`.
- Teste de DAO falhando com erro de conexão → o MySQL precisa estar ligado e o `db.properties` preenchido.
