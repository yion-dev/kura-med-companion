.PHONY: help build release-phone bundle run launch emu logs devices clean test

ROOT_DIR := ..

help:
	@$(MAKE) -s -C $(ROOT_DIR) help
	@echo "  make test      Run Python ML unit tests (shortcut from ml/)"

build release-phone bundle run launch emu logs devices clean:
	@$(MAKE) -s -C $(ROOT_DIR) $@ AVD="$(AVD)"

test:
	@./.venv/bin/python -m unittest discover -s tests -v
