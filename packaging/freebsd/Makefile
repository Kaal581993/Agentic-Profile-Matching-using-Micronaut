PORTNAME=	talentmatch-desktop
DISTVERSIONPREFIX=	v
DISTVERSION=	1.3.0
CATEGORIES=	deskutils

MAINTAINER=	viral.prajapati.nmims@gmail.com
COMMENT=	Qt 6 / QML desktop client for TalentMatch AI (Micronaut + LangChain4j)
WWW=		https://github.com/Kaal581993/Agentic-Profile-Matching-using-Micronaut

LICENSE=	MIT
LICENSE_FILE=	${WRKSRC}/LICENSE

USES=		cmake qt:6
USE_GITHUB=	yes
GH_ACCOUNT=	Kaal581993
GH_PROJECT=	Agentic-Profile-Matching-using-Micronaut
USE_QT=		base declarative

CMAKE_SOURCE_PATH=	${WRKSRC}/desktop-qml

do-install:
	${INSTALL_PROGRAM} ${BUILD_WRKSRC}/talentmatch-desktop ${STAGEDIR}${PREFIX}/bin/talentmatch-desktop
	${INSTALL_DATA} ${WRKSRC}/desktop-qml/assets/talentmatch-desktop.desktop \
		${STAGEDIR}${DESKTOPDIR}/talentmatch-desktop.desktop

.include <bsd.port.mk>
