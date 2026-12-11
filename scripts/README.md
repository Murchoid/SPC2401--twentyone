# Scripts (`scripts/`)

Place helper launch or benchmark scripts here once the `TODO` implementations in `ServerBootstrap`, `LecturerConsoleApp`, and `StudentConsoleApp` are complete.

Recommended scripts to add when ready:
- `start-registry.sh` — starts `rmiregistry 1099 -J-cp -Jtarget/classes`
- `start-server.sh` — starts `ke.kyu.campusgrade.server.bootstrap.ServerBootstrap`
- `start-student.sh` — starts `ke.kyu.campusgrade.client.student.StudentConsoleApp`
- `start-lecturer.sh` — starts `ke.kyu.campusgrade.client.lecturer.LecturerConsoleApp`
