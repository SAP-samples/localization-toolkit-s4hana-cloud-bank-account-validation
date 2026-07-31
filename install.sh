#!/usr/bin/env bash
mvn clean install
cf api https://api.cf.sap.hana.ondemand.com
cf login --sso
cf push -f src/manifest_bas.yml