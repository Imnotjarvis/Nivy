#!/bin/bash
# For this run alone: the file $2 as a note on the run, under the title $1.
echo "::notice title=$1::$(tail -c 12000 "$2" | sed 's/%/%25/g' | sed ':a;N;$!ba;s/\r//g;s/\n/%0A/g')"
