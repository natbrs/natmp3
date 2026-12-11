#!/usr/bin/env bash

tag="${1:?A version tag is required}"
version="${tag#v}"
pattern='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*)?(\+[0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*)?$'
if [[ "$tag" != v* || ! "$version" =~ $pattern ]]; then
  echo "Invalid SemVer tag: $tag" >&2
  return 1
fi

major="${BASH_REMATCH[1]}"
minor="${BASH_REMATCH[2]}"
patch="${BASH_REMATCH[3]}"
if (( ${#major} > 3 || ${#minor} > 3 || ${#patch} > 5 )) \
    || (( 10#$major > 255 || 10#$minor > 255 || 10#$patch > 65535 )); then
  echo "Version exceeds Windows MSI limits (255.255.65535): $tag" >&2
  return 1
fi

without_metadata="${version%%+*}"
is_prerelease=false
if [[ "$without_metadata" == *-* ]]; then
  is_prerelease=true
  prerelease="${without_metadata#*-}"
  IFS='.' read -r -a identifiers <<< "$prerelease"
  for identifier in "${identifiers[@]}"; do
    if [[ "$identifier" =~ ^[0-9]+$ && ${#identifier} -gt 1 && "$identifier" == 0* ]]; then
      echo "Numeric prerelease identifiers cannot have leading zeroes: $tag" >&2
      return 1
    fi
  done
fi

VERSION="$version"
INSTALLER_VERSION="$major.$minor.$patch"
IS_PRERELEASE="$is_prerelease"
export VERSION INSTALLER_VERSION IS_PRERELEASE
