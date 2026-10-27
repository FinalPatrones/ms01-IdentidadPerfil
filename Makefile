# Calidad de ms01 en local. Lo mismo corre en GitHub Actions en los PR hacia main
# (.github/workflows/calidad.yml).
#   make calidad       javac -Werror + Checkstyle + PMD + pruebas + cobertura >= 80 %
#   make lint          solo compilación y linters
#   make integracion   colección Postman contra un ms01 y un ms08 (simulado) ya levantados

MS01_URL ?= http://localhost:8080
MS08_URL ?= http://localhost:3000

.PHONY: calidad lint pruebas integracion

calidad:
	./mvnw -B verify

lint:
	./mvnw -B compile checkstyle:check pmd:check

pruebas:
	./mvnw -B test

integracion:
	npx -y newman run postman/ms01-identidad.postman_collection.json -e postman/local.postman_environment.json \
		--env-var baseUrl=$(MS01_URL) --env-var ms08Url=$(MS08_URL)
