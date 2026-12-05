# port2: перенос Бори на новейший Minecraft (только для себя, репозиторий приватный)

Workflow `port-build` сам: узнаёт актуальные версии (Fabric meta + пример-мод), берёт исходники из последнего успешного
`port-remap`, раскладывает их, применяет `renames.txt` и `overlay/`, компилирует под Java 25 и выкладывает Artifact
`port-errors` (там `errors.txt`, `top.txt`, `build.log`). Присылай мне этот Artifact, я дописываю правила.
